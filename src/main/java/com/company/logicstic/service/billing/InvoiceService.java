package com.company.logicstic.service.billing;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.common.enums.InvoiceStatus;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.invoice.CreateInvoiceRequest;
import com.company.logicstic.dto.invoice.InvoiceLineView;
import com.company.logicstic.dto.invoice.InvoiceView;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ErrorCode;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.InvoiceMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceLineRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class InvoiceService {

    /** Canonical statuses accepted from the legacy CRUD surface. */
    private static final Set<String> ALLOWED_STATUSES =
            Arrays.stream(InvoiceStatus.values()).map(Enum::name).collect(Collectors.toUnmodifiableSet());

    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final LoadRepository loadRepository;
    private final InvoiceMapper invoiceMapper;
    private final InvoiceLineRepository invoiceLines;

    public PagedResponse<InvoiceView> search(
            String status,
            String type,
            UUID customerId,
            String invoicePurpose,
            UUID billingChainId,
            UUID ratingSnapshotId,
            UUID employeeId,
            int page,
            int pageSize,
            String orderBy,
            boolean descending) {
        if (employeeId != null) {
            throw new BadRequestException(
                    "INVOICE_LEGACY_PAYROLL_FIELD",
                    "Filtering invoices by deprecated employee payroll field is no longer supported");
        }
        Sort sort = QuerySortPolicy.sort("invoices", orderBy, descending);
        var pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(invoiceRepository
                .search(
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.INVOICES_STATUS, status),
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.INVOICES_TYPE, type),
                        customerId,
                        invoicePurpose,
                        billingChainId,
                        ratingSnapshotId,
                        pageable)
                .map(invoiceMapper::toView));
    }

    public InvoiceView getById(UUID id) {
        return invoiceRepository
                .findById(id)
                .map(invoiceMapper::toView)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
    }

    public List<InvoiceLineView> lines(UUID id) {
        if (!invoiceRepository.existsById(id)) {
            throw new ResourceNotFoundException("Invoice not found: " + id);
        }
        return invoiceLines.findByInvoiceId(id);
    }

    @Transactional
    public InvoiceView create(CreateInvoiceRequest request) {
        rejectLegacyPayrollFields(request);
        requireValidStatus(request);
        InvoiceTotal total = computeTotal(request);
        Invoice invoice = invoiceMapper.toEntity(request);
        applyEnums(invoice, request);
        applyTotal(invoice, total);
        resolveRelations(invoice, request);
        // Flush so the IDENTITY-generated number is read back into the create response.
        return invoiceMapper.toView(invoiceRepository.saveAndFlush(invoice));
    }

    @Transactional
    public InvoiceView update(UUID id, CreateInvoiceRequest request) {
        rejectLegacyPayrollFields(request);
        requireValidStatus(request);
        InvoiceTotal total = computeTotal(request);
        Invoice invoice = invoiceRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
        requireEditable(invoice);
        invoiceMapper.updateEntity(request, invoice);
        applyEnums(invoice, request);
        applyTotal(invoice, total);
        resolveRelations(invoice, request);
        return invoiceMapper.toView(invoiceRepository.save(invoice));
    }

    @Transactional
    public void delete(UUID id) {
        requireEditable(invoiceRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id)));
        invoiceRepository.deleteById(id);
    }

    private void resolveRelations(Invoice invoice, CreateInvoiceRequest req) {
        if (req.loadId() != null) {
            invoice.setLoad(loadRepository
                    .findById(req.loadId())
                    .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + req.loadId())));
        } else {
            invoice.setLoad(null);
        }

        if (req.customerId() != null) {
            invoice.setCustomer(customerRepository
                    .findById(req.customerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + req.customerId())));
        } else {
            invoice.setCustomer(null);
        }
    }

    private void requireEditable(Invoice invoice) {
        InvoiceStatus status = InvoiceStatus.fromString(invoice.getStatus());
        if (invoice.getInvoicePurpose() != null || status != InvoiceStatus.DRAFT) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    ErrorCode.INVOICE_HISTORY_IMMUTABLE.code(),
                    "Rated documents require billing commands; only draft invoices can be edited or deleted",
                    Map.of("status", invoice.getStatus() != null ? invoice.getStatus() : "null"));
        }
    }

    private record InvoiceTotal(BigDecimal amount, String currency) {}

    /**
     * The invoice total is owned by the server: total = subtotal + tax, in one currency.
     * Clients may omit totalAmount/totalCurrency; a supplied value must agree with the
     * computed one so a stale client cannot store an inconsistent total.
     */
    private InvoiceTotal computeTotal(CreateInvoiceRequest request) {
        String currency = CurrencyGuard.normalize(request.subtotalCurrency());
        CurrencyGuard.requireSameCurrency(currency, request.taxTotalCurrency());
        if (request.totalCurrency() != null && !request.totalCurrency().isBlank()) {
            CurrencyGuard.requireSameCurrency(currency, request.totalCurrency());
        }
        BigDecimal total = request.subtotalAmount().add(request.taxTotalAmount());
        if (request.totalAmount() != null && request.totalAmount().compareTo(total) != 0) {
            throw new BadRequestException(
                    "INVOICE_TOTAL_MISMATCH",
                    "Invoice total must equal subtotal plus tax (" + total.toPlainString() + " " + currency + ")");
        }
        return new InvoiceTotal(total, currency);
    }

    /** Stores the canonical UPPER_SNAKE values; tax behavior defaults to EXCLUSIVE. */
    private static void applyEnums(Invoice invoice, CreateInvoiceRequest request) {
        invoice.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.INVOICES_STATUS, request.status()));
        invoice.setType(ApiEnumVocabulary.require(ApiEnumVocabulary.INVOICES_TYPE, request.type()));
        invoice.setTaxBehavior(ApiEnumVocabulary.requireOrDefault(
                ApiEnumVocabulary.INVOICES_TAX_BEHAVIOR, request.taxBehavior(), "EXCLUSIVE"));
    }

    private static void applyTotal(Invoice invoice, InvoiceTotal total) {
        invoice.setSubtotalCurrency(total.currency());
        invoice.setTaxTotalCurrency(total.currency());
        invoice.setTotalAmount(total.amount());
        invoice.setTotalCurrency(total.currency());
    }

    private void rejectLegacyPayrollFields(CreateInvoiceRequest request) {
        if (request == null || request.hasLegacyPayrollFields()) {
            throw new BadRequestException(
                    "INVOICE_LEGACY_PAYROLL_FIELD",
                    "Invoice employee, payroll period and distance fields are deprecated and cannot be supplied");
        }
    }

    /**
     * Legacy CRUD must not persist a status the billing guard cannot interpret.
     * {@link InvoiceStatus#fromString} falls back to DRAFT for unknown values, which would
     * silently make an issued invoice editable again, so unknown statuses are rejected here
     * instead of being stored and misread later.
     */
    private void requireValidStatus(CreateInvoiceRequest request) {
        String status = request.status();
        if (status == null || !ALLOWED_STATUSES.contains(status.trim().toUpperCase(Locale.ROOT))) {
            throw new BadRequestException(
                    "INVOICE_STATUS_INVALID", "Invoice status must be one of " + ALLOWED_STATUSES);
        }
    }
}
