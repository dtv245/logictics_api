package com.company.logicstic.service.driver;

import com.company.logicstic.common.DriverIdentifierFingerprint;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverlicense.CreateDriverLicenseRequest;
import com.company.logicstic.dto.driverlicense.DriverLicenseSensitiveView;
import com.company.logicstic.dto.driverlicense.DriverLicenseView;
import com.company.logicstic.dto.driverlicense.UpdateDriverLicenseRequest;
import com.company.logicstic.entity.Document;
import com.company.logicstic.entity.DriverLicense;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverLicenseMapper;
import com.company.logicstic.repository.DocumentRepository;
import com.company.logicstic.repository.DriverLicenseRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Set;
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
public class DriverLicenseService {
    private static final Set<String> LEGACY_LICENSE_DOCUMENT_TYPES = Set.of("GPLX", "DRIVER_LICENSE");
    private static final Set<String> IMAGE_DOCUMENT_TYPES =
            Set.of("GPLX", "DRIVER_LICENSE", "DRIVER_LICENSE_FRONT", "DRIVER_LICENSE_BACK");

    private final DriverLicenseRepository licenses;
    private final DriverLookup drivers;
    private final DocumentRepository documents;
    private final DriverLicenseMapper mapper;
    private final DriverExpiryStatusCalculator expiry;
    private final Clock clock;

    public PagedResponse<DriverLicenseView> list(
            UUID driverId, int page, int pageSize, String orderBy, boolean descending) {
        drivers.require(driverId);
        var pageable = PaginationValidator.pageRequest(
                page, pageSize, Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, sortProperty(orderBy)));
        return PagedResponse.from(licenses.findByEmployee_Id(driverId, pageable).map(this::view));
    }

    public DriverLicenseView get(UUID driverId, UUID licenseId) {
        drivers.require(driverId);
        return view(requireLicense(driverId, licenseId));
    }

    public DriverLicenseSensitiveView getSensitive(UUID driverId, UUID licenseId) {
        drivers.require(driverId);
        return mapper.toSensitiveView(requireLicense(driverId, licenseId));
    }

    @Transactional
    public DriverLicenseView create(UUID driverId, CreateDriverLicenseRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        String country = normalizeCountry(request.issuingCountry());
        String licenseNumber = request.licenseNumber().trim();
        String hmac = DriverIdentifierFingerprint.license(licenseNumber, driverId, country);
        ensureUnique(driverId, country, hmac, null);

        DriverLicense license = new DriverLicense();
        license.setEmployee(driver);
        apply(
                license,
                request.licenseClass(),
                request.endorsements(),
                country,
                request.issuingRegion(),
                request.issuedDate(),
                request.expiryDate(),
                request.issuedPlace(),
                request.remainingPoints(),
                request.medicalCertificateExpiryDate(),
                request.documentId(),
                request.frontImageDocumentId(),
                request.backImageDocumentId());
        license.setLicenseNumber(licenseNumber);
        license.setLicenseNumberHmac(hmac);
        license.setStatus("active");
        return view(save(license));
    }

    @Transactional
    public DriverLicenseView update(UUID driverId, UUID licenseId, UpdateDriverLicenseRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        DriverLicense license = requireLicense(driverId, licenseId);
        String country = normalizeCountry(request.issuingCountry());
        String licenseNumber = StringUtils.hasText(request.licenseNumber())
                ? request.licenseNumber().trim()
                : license.getLicenseNumber();
        String hmac = DriverIdentifierFingerprint.license(licenseNumber, driverId, country);
        ensureUnique(driverId, country, hmac, licenseId);

        apply(
                license,
                request.licenseClass(),
                request.endorsements(),
                country,
                request.issuingRegion(),
                request.issuedDate(),
                request.expiryDate(),
                request.issuedPlace(),
                request.remainingPoints(),
                request.medicalCertificateExpiryDate(),
                request.documentId(),
                request.frontImageDocumentId(),
                request.backImageDocumentId());
        license.setLicenseNumber(licenseNumber);
        license.setLicenseNumberHmac(hmac);
        license.setStatus(Boolean.TRUE.equals(request.active()) ? "active" : "inactive");
        license.setEmployee(driver);
        return view(save(license));
    }

    @Transactional
    public void deactivate(UUID driverId, UUID licenseId) {
        drivers.requireForUpdate(driverId);
        DriverLicense license = requireLicense(driverId, licenseId);
        license.setStatus("inactive");
        save(license);
    }

    private DriverLicenseView view(DriverLicense license) {
        return mapper.toView(
                license, expiry.status(license.getExpiresAt()), expiry.status(license.getMedicalCertExpiresAt()));
    }

    private void apply(
            DriverLicense license,
            String licenseClass,
            String endorsements,
            String country,
            String issuingRegion,
            OffsetDateTime issuedDate,
            OffsetDateTime expiryDate,
            String issuedPlace,
            Integer remainingPoints,
            OffsetDateTime medicalCertificateExpiryDate,
            UUID documentId,
            UUID frontImageDocumentId,
            UUID backImageDocumentId) {
        if (!expiryDate.isAfter(issuedDate)) {
            throw new BadRequestException("INVALID_LICENSE_DATES", "Expiry date must be after the issue date");
        }
        if (issuedDate.isAfter(OffsetDateTime.now(clock))) {
            throw new BadRequestException("INVALID_LICENSE_DATES", "Issue date cannot be in the future");
        }
        if (remainingPoints != null && (remainingPoints < 0 || remainingPoints > 12)) {
            throw new BadRequestException(
                    "INVALID_LICENSE_POINTS", "Remaining licence points must be between 0 and 12");
        }
        license.setLicenseClass(licenseClass.trim());
        license.setEndorsements(endorsements == null ? "" : endorsements.trim());
        license.setIssuingCountry(country);
        license.setIssuingRegion(Texts.blankToNull(issuingRegion));
        license.setIssuedDate(issuedDate);
        license.setExpiresAt(expiryDate);
        license.setMedicalCertExpiresAt(medicalCertificateExpiryDate);
        license.setIssuedPlace(Texts.blankToNull(issuedPlace));
        license.setRemainingPoints(remainingPoints == null ? null : remainingPoints.shortValue());
        license.setDocument(requireDocument(documentId, license.getEmployee().getId(), LEGACY_LICENSE_DOCUMENT_TYPES));
        license.setFrontImageDocument(
                requireDocument(frontImageDocumentId, license.getEmployee().getId(), IMAGE_DOCUMENT_TYPES));
        license.setBackImageDocument(
                requireDocument(backImageDocumentId, license.getEmployee().getId(), IMAGE_DOCUMENT_TYPES));
    }

    private Document requireDocument(UUID documentId, UUID driverId, Set<String> allowedTypes) {
        if (documentId == null) {
            return null;
        }
        Document document = documents
                .findByIdAndEmployee_Id(documentId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver document not found: " + documentId));
        String type =
                document.getType() == null ? "" : document.getType().trim().toUpperCase(Locale.ROOT);
        if (!allowedTypes.contains(type)) {
            throw new BadRequestException(
                    "INVALID_DRIVER_DOCUMENT_TYPE", "Linked document must be a driving licence document");
        }
        return document;
    }

    private void ensureUnique(UUID driverId, String country, String hmac, UUID currentId) {
        boolean duplicate = currentId == null
                ? licenses.existsByEmployee_IdAndLicenseNumberHmacAndIssuingCountry(driverId, hmac, country)
                : licenses.existsByEmployee_IdAndLicenseNumberHmacAndIssuingCountryAndIdNot(
                        driverId, hmac, country, currentId);
        if (duplicate) {
            throw duplicateLicense();
        }
    }

    private DriverLicense save(DriverLicense license) {
        try {
            return licenses.saveAndFlush(license);
        } catch (DataIntegrityViolationException ex) {
            // Do not include the license number, SQL value, or document contents in the response.
            throw duplicateLicense();
        }
    }

    private static ConflictException duplicateLicense() {
        return new ConflictException("DRIVER_LICENSE_CONFLICT", "A driving licence with these details already exists");
    }

    private DriverLicense requireLicense(UUID driverId, UUID licenseId) {
        return licenses.findByIdAndEmployee_Id(licenseId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver license not found: " + licenseId));
    }

    private static String sortProperty(String field) {
        return switch (field == null ? "createdAt" : field) {
            case "id" -> "id";
            case "licenseClass" -> "licenseClass";
            case "issuedDate" -> "issuedDate";
            case "expiryDate" -> "expiresAt";
            case "active" -> "status";
            case "createdAt" -> "createdAt";
            default ->
                throw new BadRequestException("INVALID_SORT_FIELD", "Choose a supported driving licence sort field");
        };
    }

    private static String normalizeCountry(String country) {
        return country.trim().toUpperCase(Locale.ROOT);
    }
}
