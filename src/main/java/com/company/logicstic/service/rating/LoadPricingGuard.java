package com.company.logicstic.service.rating;

import com.company.logicstic.domain.rating.RatingQuote;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadPricingProvenance;
import com.company.logicstic.dto.rating.RatingQuoteRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.repository.EmployeeRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Kiểm giá cước khi tạo Load, TRƯỚC transaction (có gọi tuyến đường qua mạng).
 * Không tin số tiền client gửi: QUOTE thì tính lại báo giá trên máy chủ và so khớp;
 * MANUAL thì chỉ ADMIN/ACCOUNTANT, bắt buộc lý do, ghi lại giá báo (nếu tính được) để audit.
 */
@Component
public class LoadPricingGuard {
    public static final String QUOTE = "QUOTE";
    public static final String MANUAL = "MANUAL";
    public static final String UNVERIFIED = "UNVERIFIED";
    private static final Set<String> OVERRIDE_ROLES = Set.of("ROLE_ADMIN", "ROLE_ACCOUNTANT");

    /** Kết quả kiểm giá, được LoadCreationService ghi vào load_pricing_decisions trong cùng transaction tạo Load. */
    public record Decision(
            String source,
            BigDecimal finalAmount,
            String currency,
            RatingQuote quote,
            String reason,
            UUID actorId,
            String actorSubject) {}

    private final RatingQuoteService quotes;
    private final EmployeeRepository employees;
    private final boolean requireProvenance;

    public LoadPricingGuard(
            RatingQuoteService quotes,
            EmployeeRepository employees,
            @Value("${app.loads.pricing.require-provenance:false}") boolean requireProvenance) {
        this.quotes = quotes;
        this.employees = employees;
        this.requireProvenance = requireProvenance;
    }

    public Decision verify(CreateLoadRequest request, String correlationId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ForbiddenException("Authenticated actor required");
        }
        String subject = auth.getName();
        UUID actor = employees.findByEmail(subject).map(e -> e.getId()).orElse(null);
        LoadPricingProvenance pricing = request.pricing();
        String currency = request.deliveryCostCurrency();
        if (pricing == null) {
            if (requireProvenance) {
                throw new BadRequestException(
                        "LOAD_PRICING_PROVENANCE_REQUIRED", "pricing.source QUOTE or MANUAL is required");
            }
            return new Decision(UNVERIFIED, request.deliveryCostAmount(), currency, null, null, actor, subject);
        }
        if (QUOTE.equals(pricing.source())) {
            if (isBlank(pricing.quoteResultHash())) {
                throw new BadRequestException(
                        "LOAD_PRICING_PROVENANCE_REQUIRED", "quoteResultHash is required for a quoted price");
            }
            RatingQuote quote = quotes.quote(quoteRequest(request, pricing.pricingDate()), correlationId);
            if (!quote.resultHash().equals(pricing.quoteResultHash())
                    || request.deliveryCostAmount() == null
                    || quote.subtotal().compareTo(request.deliveryCostAmount()) != 0) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "LOAD_QUOTE_CHANGED",
                        "The quote changed since it was shown; recalculate the price before saving");
            }
            return new Decision(QUOTE, request.deliveryCostAmount(), currency, quote, null, actor, subject);
        }
        if (MANUAL.equals(pricing.source())) {
            if (auth.getAuthorities().stream().noneMatch(a -> OVERRIDE_ROLES.contains(a.getAuthority()))) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "LOAD_PRICE_OVERRIDE_FORBIDDEN",
                        "Manual price requires ADMIN or ACCOUNTANT");
            }
            if (isBlank(pricing.reason())) {
                throw new BadRequestException(
                        "LOAD_PRICE_OVERRIDE_REASON_REQUIRED", "A reason is required for a manual price");
            }
            if (actor == null) {
                throw new ForbiddenException("Manual price actor must map to a tenant employee");
            }
            return new Decision(
                    MANUAL,
                    request.deliveryCostAmount(),
                    currency,
                    bestEffortQuote(request, correlationId),
                    pricing.reason().trim(),
                    actor,
                    subject);
        }
        throw new BadRequestException("LOAD_PRICING_PROVENANCE_REQUIRED", "Unsupported pricing.source");
    }

    /** Giá báo "trước khi sửa" cho audit; không chặn việc sửa tay khi chưa có bảng giá hay tuyến đường. */
    private RatingQuote bestEffortQuote(CreateLoadRequest request, String correlationId) {
        if (request.pricing().pricingDate() == null) {
            return null;
        }
        try {
            return quotes.quote(quoteRequest(request, request.pricing().pricingDate()), correlationId);
        } catch (ApiException ex) {
            return null;
        }
    }

    static RatingQuoteRequest quoteRequest(CreateLoadRequest r, LocalDate pricingDate) {
        if (pricingDate == null) {
            throw new BadRequestException(
                    "LOAD_PRICING_DATE_REQUIRED", "pricing.pricingDate is required for a quoted price");
        }
        String service = isBlank(r.type()) ? null : r.type().trim();
        return new RatingQuoteRequest(
                r.customerId(),
                pricingDate,
                r.deliveryCostCurrency(),
                null,
                null,
                null,
                null,
                service,
                null,
                r.originLocationLatitude(),
                r.originLocationLongitude(),
                r.destinationLocationLatitude(),
                r.destinationLocationLongitude());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
