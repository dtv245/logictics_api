package com.company.logicstic.service.driver;

import com.company.logicstic.common.DriverIdentifierFingerprint;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverprofile.CreateDriverInsuranceRequest;
import com.company.logicstic.dto.driverprofile.DriverInsuranceSensitiveView;
import com.company.logicstic.dto.driverprofile.DriverInsuranceView;
import com.company.logicstic.dto.driverprofile.UpdateDriverInsuranceRequest;
import com.company.logicstic.entity.DriverInsurance;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverInsuranceMapper;
import com.company.logicstic.repository.DriverInsuranceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DriverInsuranceService {
    private static final String SOCIAL_INSURANCE_KIND = "driver-social-insurance-number";
    private static final String HEALTH_CARD_KIND = "driver-health-insurance-card";

    private final DriverInsuranceRepository insurances;
    private final DriverLookup drivers;
    private final DriverInsuranceMapper mapper;
    private final DriverExpiryStatusCalculator expiry;

    public PagedResponse<DriverInsuranceView> list(
            UUID driverId, int page, int pageSize, String orderBy, boolean descending) {
        drivers.require(driverId);
        String property = switch (orderBy == null ? "participationStartDate" : orderBy) {
            case "participationStartDate" -> "participationStartDate";
            case "healthInsuranceExpiryDate" -> "healthInsuranceExpiryDate";
            case "insuredSalary" -> "insuredSalary";
            case "createdAt" -> "createdAt";
            default -> throw new BadRequestException("INVALID_SORT_FIELD", "Choose a supported insurance sort field");
        };
        var pageable = PaginationValidator.pageRequest(
                page, pageSize, Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, property));
        return PagedResponse.from(
                insurances.findByEmployee_Id(driverId, pageable).map(this::view));
    }

    public DriverInsuranceView get(UUID driverId, UUID insuranceId) {
        drivers.require(driverId);
        return view(requireInsurance(driverId, insuranceId));
    }

    public DriverInsuranceSensitiveView getSensitive(UUID driverId, UUID insuranceId) {
        drivers.require(driverId);
        DriverInsurance insurance = requireInsurance(driverId, insuranceId);
        return mapper.toSensitiveView(insurance, expiry.status(insurance.getHealthInsuranceExpiryDate()));
    }

    @Transactional
    public DriverInsuranceView create(UUID driverId, CreateDriverInsuranceRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        DriverInsurance insurance = new DriverInsurance();
        insurance.setEmployee(driver);
        apply(
                insurance,
                request.socialInsuranceNumber(),
                request.healthInsuranceCardNumber(),
                request.registeredClinic(),
                request.participationStartDate(),
                request.participationEndDate(),
                request.socialInsuranceStatus(),
                request.healthInsuranceStatus(),
                request.unemploymentInsuranceStatus(),
                request.insuredSalary(),
                request.healthInsuranceExpiryDate(),
                request.note());
        insurance.setActive(true);
        return view(save(insurance));
    }

    @Transactional
    public DriverInsuranceView update(UUID driverId, UUID insuranceId, UpdateDriverInsuranceRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        DriverInsurance insurance = requireInsurance(driverId, insuranceId);
        apply(
                insurance,
                request.socialInsuranceNumber(),
                request.healthInsuranceCardNumber(),
                request.registeredClinic(),
                request.participationStartDate(),
                request.participationEndDate(),
                request.socialInsuranceStatus(),
                request.healthInsuranceStatus(),
                request.unemploymentInsuranceStatus(),
                request.insuredSalary(),
                request.healthInsuranceExpiryDate(),
                request.note());
        insurance.setActive(Boolean.TRUE.equals(request.active()));
        insurance.setEmployee(driver);
        return view(save(insurance));
    }

    @Transactional
    public void deactivate(UUID driverId, UUID insuranceId) {
        drivers.requireForUpdate(driverId);
        DriverInsurance insurance = requireInsurance(driverId, insuranceId);
        insurance.setActive(false);
        save(insurance);
    }

    private DriverInsuranceView view(DriverInsurance insurance) {
        return mapper.toView(insurance, expiry.status(insurance.getHealthInsuranceExpiryDate()));
    }

    private void apply(
            DriverInsurance insurance,
            String socialInsuranceNumber,
            String healthInsuranceCardNumber,
            String registeredClinic,
            LocalDate startDate,
            LocalDate endDate,
            String socialStatus,
            String healthStatus,
            String unemploymentStatus,
            BigDecimal insuredSalary,
            LocalDate healthExpiry,
            String note) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BadRequestException(
                    "INVALID_INSURANCE_DATES", "Participation end date cannot precede its start date");
        }
        if (insuredSalary != null && insuredSalary.signum() < 0) {
            throw new BadRequestException("INVALID_INSURED_SALARY", "Insured salary cannot be negative");
        }
        insurance.setRegisteredClinic(Texts.blankToNull(registeredClinic));
        insurance.setParticipationStartDate(startDate);
        insurance.setParticipationEndDate(endDate);
        insurance.setSocialInsuranceStatus(Texts.blankToNull(socialStatus));
        insurance.setHealthInsuranceStatus(Texts.blankToNull(healthStatus));
        insurance.setUnemploymentInsuranceStatus(Texts.blankToNull(unemploymentStatus));
        insurance.setInsuredSalary(insuredSalary);
        insurance.setHealthInsuranceExpiryDate(healthExpiry);
        insurance.setNote(Texts.blankToNull(note));
        applyIdentifier(insurance, socialInsuranceNumber, true);
        applyIdentifier(insurance, healthInsuranceCardNumber, false);
    }

    private void applyIdentifier(DriverInsurance insurance, String submitted, boolean social) {
        if (!StringUtils.hasText(submitted)) {
            return;
        }
        String normalized = submitted.trim();
        if (normalized.matches("\\*{4}[A-Za-z0-9]{4}")) {
            String current = social ? insurance.getSocialInsuranceNumber() : insurance.getHealthInsuranceCardNumber();
            if (!StringUtils.hasText(current) || !Texts.mask(current).equals(normalized.toUpperCase(Locale.ROOT))) {
                throw new BadRequestException(
                        "MASKED_IDENTIFIER_CANNOT_BE_CHANGED",
                        "A masked insurance identifier can only be sent back unchanged");
            }
            return;
        }
        if (!normalized.matches("[A-Za-z0-9 -]{8,20}")) {
            throw new BadRequestException(
                    "INVALID_INSURANCE_IDENTIFIER", "The supplied insurance identifier is invalid");
        }
        String canonical = normalized.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
        String hmac =
                DriverIdentifierFingerprint.identifier(canonical, social ? SOCIAL_INSURANCE_KIND : HEALTH_CARD_KIND);
        if (social) {
            insurance.setSocialInsuranceNumber(canonical);
            insurance.setSocialInsuranceNumberHmac(hmac);
        } else {
            insurance.setHealthInsuranceCardNumber(canonical);
            insurance.setHealthInsuranceCardNumberHmac(hmac);
        }
    }

    private DriverInsurance save(DriverInsurance insurance) {
        try {
            return insurances.saveAndFlush(insurance);
        } catch (DataIntegrityViolationException conflict) {
            throw new ConflictException("DRIVER_INSURANCE_CONFLICT", "The insurance record conflicts with stored data");
        }
    }

    private DriverInsurance requireInsurance(UUID driverId, UUID insuranceId) {
        return insurances
                .findByIdAndEmployee_Id(insuranceId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver insurance record not found: " + insuranceId));
    }
}
