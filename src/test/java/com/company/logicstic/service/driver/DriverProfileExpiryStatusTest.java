package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.driverprofile.ExpiryStatus;
import com.company.logicstic.entity.Document;
import com.company.logicstic.entity.DriverCertification;
import com.company.logicstic.entity.DriverHealthCheck;
import com.company.logicstic.entity.DriverInsurance;
import com.company.logicstic.entity.DriverLicense;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmploymentContract;
import com.company.logicstic.mapper.DriverCertificationMapper;
import com.company.logicstic.mapper.DriverHealthCheckMapper;
import com.company.logicstic.mapper.DriverInsuranceMapper;
import com.company.logicstic.mapper.DriverLicenseMapper;
import com.company.logicstic.mapper.EmploymentContractMapper;
import com.company.logicstic.repository.DocumentRepository;
import com.company.logicstic.repository.DriverCertificationRepository;
import com.company.logicstic.repository.DriverHealthCheckRepository;
import com.company.logicstic.repository.DriverInsuranceRepository;
import com.company.logicstic.repository.DriverLicenseRepository;
import com.company.logicstic.repository.EmploymentContractRepository;
import com.company.logicstic.service.system.DocumentService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/** Every view carries the expiry status of its own date, counted on the Vietnamese calendar day. */
class DriverProfileExpiryStatusTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);
    private static final LocalDate EXPIRED = TODAY.minusDays(1);
    private static final LocalDate EXPIRING_SOON = TODAY.plusDays(30);
    private static final LocalDate VALID = TODAY.plusDays(31);

    private final UUID driverId = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final Employee driver = new Employee();
    private final DriverLookup drivers = mock(DriverLookup.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-06-14T17:30:00Z"), ZoneOffset.UTC);
    private final DriverExpiryStatusCalculator expiry = new DriverExpiryStatusCalculator(30, "Asia/Ho_Chi_Minh", clock);

    @Test
    void certificationViews() {
        var repository = mock(DriverCertificationRepository.class);
        var service =
                new DriverCertificationService(repository, drivers, documents, new DriverCertificationMapper(), expiry);
        var certification = new DriverCertification();
        certification.setEmployee(driver);
        certification.setExpiryDate(EXPIRED);
        when(repository.findByIdAndEmployee_Id(id, driverId)).thenReturn(Optional.of(certification));
        when(repository.findByEmployee_Id(eq(driverId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(certification)));

        assertEquals(ExpiryStatus.EXPIRED, service.get(driverId, id).expiryStatus());
        assertEquals(
                ExpiryStatus.EXPIRED,
                service.list(driverId, 1, 20, null, true).items().getFirst().expiryStatus());
    }

    @Test
    void healthCheckView() {
        var repository = mock(DriverHealthCheckRepository.class);
        var service =
                new DriverHealthCheckService(repository, drivers, documents, new DriverHealthCheckMapper(), expiry);
        var check = new DriverHealthCheck();
        check.setEmployee(driver);
        check.setExpiryDate(EXPIRING_SOON);
        when(repository.findByIdAndEmployee_Id(id, driverId)).thenReturn(Optional.of(check));

        assertEquals(ExpiryStatus.EXPIRING_SOON, service.get(driverId, id).expiryStatus());
    }

    @Test
    void insuranceViewAndSensitiveViewUseTheHealthInsuranceCardDate() {
        var repository = mock(DriverInsuranceRepository.class);
        var service = new DriverInsuranceService(repository, drivers, new DriverInsuranceMapper(), expiry);
        var insurance = new DriverInsurance();
        insurance.setEmployee(driver);
        insurance.setParticipationEndDate(VALID);
        insurance.setHealthInsuranceExpiryDate(EXPIRED);
        when(repository.findByIdAndEmployee_Id(id, driverId)).thenReturn(Optional.of(insurance));

        assertEquals(ExpiryStatus.EXPIRED, service.get(driverId, id).expiryStatus());
        assertEquals(ExpiryStatus.EXPIRED, service.getSensitive(driverId, id).expiryStatus());
    }

    @Test
    void licenseViewKeepsTheLicenseAndMedicalDatesApart() {
        var repository = mock(DriverLicenseRepository.class);
        var service =
                new DriverLicenseService(repository, drivers, documents, new DriverLicenseMapper(), expiry, clock);
        var license = new DriverLicense();
        license.setEmployee(driver);
        license.setExpiresAt(vietnamMidnight(VALID));
        license.setMedicalCertExpiresAt(vietnamMidnight(EXPIRED));
        when(repository.findByIdAndEmployee_Id(id, driverId)).thenReturn(Optional.of(license));

        var view = service.get(driverId, id);

        assertEquals(ExpiryStatus.VALID, view.expiryStatus());
        assertEquals(ExpiryStatus.EXPIRED, view.medicalCertificateExpiryStatus());
    }

    @Test
    void contractView() {
        var repository = mock(EmploymentContractRepository.class);
        var service =
                new EmploymentContractService(repository, drivers, documents, new EmploymentContractMapper(), expiry);
        var contract = new EmploymentContract();
        contract.setEmployee(driver);
        when(repository.findByIdAndEmployee_Id(id, driverId)).thenReturn(Optional.of(contract));

        assertEquals(null, service.get(driverId, id).expiryStatus(), "no expiry date, no status");
        contract.setExpiryDate(VALID);
        assertEquals(ExpiryStatus.VALID, service.get(driverId, id).expiryStatus());
    }

    @Test
    void documentView() {
        var service = new DocumentService(documents, expiry);
        var document = new Document();
        document.setExpiryDate(TODAY);
        when(documents.findById(id)).thenReturn(Optional.of(document));

        assertEquals(ExpiryStatus.EXPIRING_SOON, service.getById(id).expiryStatus());
    }

    private static OffsetDateTime vietnamMidnight(LocalDate date) {
        return date.atStartOfDay().atOffset(ZoneOffset.ofHours(7));
    }
}
