package com.company.logicstic.service.payroll;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.PayrollRunItem;
import com.company.logicstic.entity.Payslip;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.PayrollRunItemRepository;
import com.company.logicstic.repository.PayrollRunRepository;
import com.company.logicstic.repository.PayslipRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class PayslipServiceTest {

    @Mock
    private PayrollRunRepository runs;

    @Mock
    private PayrollRunItemRepository items;

    @Mock
    private PayslipRepository payslipRepository;

    @Mock
    private EmployeeRepository employees;

    @Mock
    private PayrollReconciliationService reconciliation;

    @Mock
    private PayslipPdfRenderer pdfRenderer;

    @Mock
    private ObjectMapper json;

    @Spy
    private Clock clock = Clock.systemUTC();

    @InjectMocks
    private PayslipService payslipService;

    @BeforeEach
    void setUp() {}

    @Test
    @DisplayName("get by another employee without payroll role throws 404 ResourceNotFoundException (no leakage)")
    void get_anotherEmployeeWithoutPayrollRole_throwsNotFound() {
        UUID payslipId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID otherEmployeeId = UUID.randomUUID();

        Employee owner = new Employee();
        owner.setId(ownerId);

        PayrollRunItem item = new PayrollRunItem();
        item.setId(UUID.randomUUID());

        Payslip payslip = new Payslip();
        payslip.setId(payslipId);
        payslip.setDriver(owner);
        payslip.setItem(item);

        when(payslipRepository.findById(payslipId)).thenReturn(Optional.of(payslip));

        assertThrows(ResourceNotFoundException.class, () -> payslipService.get(payslipId, otherEmployeeId, false));
    }

    @Test
    @DisplayName("get by owning employee succeeds")
    void get_owningEmployee_succeeds() {
        UUID payslipId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        Employee owner = new Employee();
        owner.setId(ownerId);

        PayrollRunItem item = new PayrollRunItem();
        item.setId(UUID.randomUUID());

        Payslip payslip = new Payslip();
        payslip.setId(payslipId);
        payslip.setDriver(owner);
        payslip.setItem(item);
        payslip.setIssuedAt(OffsetDateTime.now());
        payslip.setIssuedBy(UUID.randomUUID());
        payslip.setSnapshotJson("{}");
        payslip.setRendererVersion("v1");
        payslip.setPdfSha256("sha256");

        when(payslipRepository.findById(payslipId)).thenReturn(Optional.of(payslip));

        var view = payslipService.get(payslipId, ownerId, false);

        assertNotNull(view);
        assertEquals(payslipId, view.id());
        assertEquals(ownerId, view.driverId());
    }

    @Test
    @DisplayName("get by another employee with payroll role succeeds")
    void get_payrollRole_succeeds() {
        UUID payslipId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID payrollOfficerId = UUID.randomUUID();

        Employee owner = new Employee();
        owner.setId(ownerId);

        PayrollRunItem item = new PayrollRunItem();
        item.setId(UUID.randomUUID());

        Payslip payslip = new Payslip();
        payslip.setId(payslipId);
        payslip.setDriver(owner);
        payslip.setItem(item);
        payslip.setIssuedAt(OffsetDateTime.now());
        payslip.setIssuedBy(UUID.randomUUID());
        payslip.setSnapshotJson("{}");
        payslip.setRendererVersion("v1");
        payslip.setPdfSha256("sha256");

        when(payslipRepository.findById(payslipId)).thenReturn(Optional.of(payslip));

        var view = payslipService.get(payslipId, payrollOfficerId, true);

        assertNotNull(view);
        assertEquals(payslipId, view.id());
    }
}
