package com.company.logicstic.service.driver;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverlicense.CreateDriverCertificationRequest;
import com.company.logicstic.dto.driverlicense.DriverCertificationView;
import com.company.logicstic.dto.driverlicense.UpdateDriverCertificationRequest;
import com.company.logicstic.entity.Document;
import com.company.logicstic.entity.DriverCertification;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverCertificationMapper;
import com.company.logicstic.repository.DocumentRepository;
import com.company.logicstic.repository.DriverCertificationRepository;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DriverCertificationService {
    private final DriverCertificationRepository certifications;
    private final DriverLookup drivers;
    private final DocumentRepository documents;
    private final DriverCertificationMapper mapper;

    public DriverCertificationService(
            DriverCertificationRepository certifications,
            DriverLookup drivers,
            DocumentRepository documents,
            DriverCertificationMapper mapper) {
        this.certifications = certifications;
        this.drivers = drivers;
        this.documents = documents;
        this.mapper = mapper;
    }

    public PagedResponse<DriverCertificationView> list(
            UUID driverId, int page, int pageSize, String orderBy, boolean descending) {
        drivers.require(driverId);
        var pageable = PaginationValidator.pageRequest(
                page, pageSize, Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, sortProperty(orderBy)));
        return PagedResponse.from(
                certifications.findByEmployee_Id(driverId, pageable).map(mapper::toView));
    }

    public DriverCertificationView get(UUID driverId, UUID certificationId) {
        drivers.require(driverId);
        return mapper.toView(requireCertification(driverId, certificationId));
    }

    @Transactional
    public DriverCertificationView create(UUID driverId, CreateDriverCertificationRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        validateDates(request.issuedDate(), request.expiryDate());
        DriverCertification certification = new DriverCertification();
        certification.setEmployee(driver);
        apply(
                certification,
                request.type(),
                request.name(),
                request.issuedDate(),
                request.expiryDate(),
                request.issuer());
        certification.setDocument(requireDocument(request.documentId(), driverId));
        certification.setStatus("active");
        return mapper.toView(certifications.saveAndFlush(certification));
    }

    @Transactional
    public DriverCertificationView update(
            UUID driverId, UUID certificationId, UpdateDriverCertificationRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        DriverCertification certification = requireCertification(driverId, certificationId);
        validateDates(request.issuedDate(), request.expiryDate());
        certification.setEmployee(driver);
        apply(
                certification,
                request.type(),
                request.name(),
                request.issuedDate(),
                request.expiryDate(),
                request.issuer());
        certification.setDocument(requireDocument(request.documentId(), driverId));
        certification.setStatus(Boolean.TRUE.equals(request.active()) ? "active" : "inactive");
        return mapper.toView(certifications.saveAndFlush(certification));
    }

    @Transactional
    public void deactivate(UUID driverId, UUID certificationId) {
        drivers.requireForUpdate(driverId);
        DriverCertification certification = requireCertification(driverId, certificationId);
        certification.setStatus("inactive");
        certifications.saveAndFlush(certification);
    }

    private void apply(
            DriverCertification certification,
            String type,
            String name,
            LocalDate issuedDate,
            LocalDate expiryDate,
            String issuer) {
        certification.setType(type.trim().toUpperCase(Locale.ROOT));
        certification.setName(name.trim());
        certification.setIssuedDate(issuedDate);
        certification.setExpiryDate(expiryDate);
        certification.setIssuer(Texts.blankToNull(issuer));
    }

    private Document requireDocument(UUID id, UUID driverId) {
        if (id == null) return null;
        Document document = documents
                .findByIdAndEmployee_Id(id, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver certification document not found: " + id));
        String type =
                document.getType() == null ? "" : document.getType().trim().toUpperCase(Locale.ROOT);
        if (!"CERTIFICATION".equals(type))
            throw new BadRequestException(
                    "INVALID_DRIVER_DOCUMENT_TYPE", "Linked document must be a certification document");
        return document;
    }

    private DriverCertification requireCertification(UUID driverId, UUID certificationId) {
        return certifications
                .findByIdAndEmployee_Id(certificationId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver certification not found: " + certificationId));
    }

    private static void validateDates(LocalDate issuedDate, LocalDate expiryDate) {
        if (issuedDate.isAfter(LocalDate.now()) || (expiryDate != null && !expiryDate.isAfter(issuedDate)))
            throw new BadRequestException("INVALID_CERTIFICATION_DATES", "Expiry date must be after the issue date");
    }

    private static String sortProperty(String field) {
        return switch (field == null ? "createdAt" : field) {
            case "id" -> "id";
            case "type" -> "type";
            case "name" -> "name";
            case "issuedDate" -> "issuedDate";
            case "expiryDate" -> "expiryDate";
            case "active" -> "status";
            case "createdAt" -> "createdAt";
            default ->
                throw new BadRequestException("INVALID_SORT_FIELD", "Choose a supported certification sort field");
        };
    }
}
