package com.company.logicstic.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.controller.billing.InvoiceController;
import com.company.logicstic.controller.customer.CustomerController;
import com.company.logicstic.controller.driver.DriverAccidentController;
import com.company.logicstic.controller.driver.DriverCertificationController;
import com.company.logicstic.controller.driver.DriverController;
import com.company.logicstic.controller.driver.DriverDependentController;
import com.company.logicstic.controller.driver.DriverEmergencyContactController;
import com.company.logicstic.controller.driver.DriverHealthCheckController;
import com.company.logicstic.controller.driver.DriverLicenseController;
import com.company.logicstic.controller.driver.DriverViolationController;
import com.company.logicstic.controller.employee.EmployeeController;
import com.company.logicstic.controller.employee.RoleController;
import com.company.logicstic.controller.fleet.FleetHistoryController;
import com.company.logicstic.controller.fleet.TruckController;
import com.company.logicstic.controller.load.ContainerController;
import com.company.logicstic.controller.load.LoadController;
import com.company.logicstic.controller.load.LoadTimelineController;
import com.company.logicstic.controller.load.TerminalController;
import com.company.logicstic.controller.payroll.DriverPayPolicyController;
import com.company.logicstic.controller.payroll.PayrollPaymentController;
import com.company.logicstic.controller.system.DocumentController;
import com.company.logicstic.controller.trip.TripController;
import com.company.logicstic.controller.trip.TripExecutionController;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.load.LoadTimelineResponse;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.repository.TenantRoleRepository;
import com.company.logicstic.service.billing.InvoiceService;
import com.company.logicstic.service.customer.CustomerService;
import com.company.logicstic.service.driver.DriverAccidentService;
import com.company.logicstic.service.driver.DriverCertificationService;
import com.company.logicstic.service.driver.DriverDependentService;
import com.company.logicstic.service.driver.DriverEmergencyContactService;
import com.company.logicstic.service.driver.DriverHealthCheckService;
import com.company.logicstic.service.driver.DriverLicenseService;
import com.company.logicstic.service.driver.DriverService;
import com.company.logicstic.service.driver.DriverViolationService;
import com.company.logicstic.service.employee.EmployeeService;
import com.company.logicstic.service.employee.RoleService;
import com.company.logicstic.service.fleet.FleetHistoryService;
import com.company.logicstic.service.fleet.TruckService;
import com.company.logicstic.service.load.ContainerService;
import com.company.logicstic.service.load.LoadCreationService;
import com.company.logicstic.service.load.LoadService;
import com.company.logicstic.service.load.LoadTimelineService;
import com.company.logicstic.service.load.TerminalService;
import com.company.logicstic.service.payroll.DriverPayPolicyService;
import com.company.logicstic.service.payroll.PayrollNoPaymentDispositionService;
import com.company.logicstic.service.payroll.payment.PayrollManualBankReconciliationService;
import com.company.logicstic.service.payroll.payment.PayrollPaymentDispatchService;
import com.company.logicstic.service.payroll.payment.PayrollPaymentSchedulingService;
import com.company.logicstic.service.rating.LoadPricingGuard;
import com.company.logicstic.service.system.CurrentUserService;
import com.company.logicstic.service.system.DocumentService;
import com.company.logicstic.service.trip.TripExecutionService;
import com.company.logicstic.service.trip.TripService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Verifies default newest-first ordering across list, history, timeline, and policy APIs. */
class NewestFirstDefaultSortContractTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void querySortPolicyWhitelistsCreatedAtForAllCoreResources() {
        List<String> resources = List.of(
                "customers",
                "employees",
                "trucks",
                "loads",
                "trips",
                "invoices",
                "payments",
                "documents",
                "inspections",
                "containers",
                "terminals");
        for (String resource : resources) {
            Sort sort = QuerySortPolicy.sort(resource, "createdAt", true);
            assertThat(sort.getOrderFor("createdAt")).isNotNull();
            assertThat(sort.getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        }
    }

    @Test
    void coreCrudControllersDefaultToCreatedAtDescending() throws Exception {
        var customers = mock(CustomerService.class);
        var employees = mock(EmployeeService.class);
        var drivers = mock(DriverService.class);
        var trucks = mock(TruckService.class);
        var loads = mock(LoadService.class);
        var trips = mock(TripService.class);
        var invoices = mock(InvoiceService.class);
        var documents = mock(DocumentService.class);
        var containers = mock(ContainerService.class);
        var terminals = mock(TerminalService.class);

        when(customers.search(null, null, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(employees.search(null, null, null, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(drivers.search(null, null, 1, 20, "createdAt", true, null)).thenReturn(emptyPage());
        when(trucks.search(null, null, null, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(loads.search(null, null, null, null, null, 1, 20, "createdAt", true))
                .thenReturn(emptyPage());
        when(trips.search(null, null, null, null, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(invoices.search(null, null, null, null, null, null, null, 1, 20, "createdAt", true))
                .thenReturn(emptyPage());
        when(documents.search(null, null, null, null, null, 1, 20, "createdAt", true))
                .thenReturn(emptyPage());
        when(containers.search(null, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(terminals.search(null, null, null, 1, 20, "createdAt", true)).thenReturn(emptyPage());

        var mvc = MockMvcBuilders.standaloneSetup(
                        new CustomerController(customers),
                        new EmployeeController(employees),
                        new DriverController(drivers),
                        new TruckController(trucks),
                        new LoadController(loads, mock(LoadPricingGuard.class), mock(LoadCreationService.class)),
                        new TripController(trips),
                        new InvoiceController(invoices),
                        new DocumentController(documents),
                        new ContainerController(containers),
                        new TerminalController(terminals))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        for (String path : List.of(
                "/api/customers",
                "/api/employees",
                "/api/drivers",
                "/api/trucks",
                "/api/loads",
                "/api/trips",
                "/api/invoices",
                "/api/documents",
                "/api/containers",
                "/api/terminals")) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }

        verify(customers).search(null, null, 1, 20, "createdAt", true);
        verify(employees).search(null, null, null, 1, 20, "createdAt", true);
        verify(drivers).search(null, null, 1, 20, "createdAt", true, null);
        verify(trucks).search(null, null, null, 1, 20, "createdAt", true);
        verify(loads).search(null, null, null, null, null, 1, 20, "createdAt", true);
        verify(trips).search(null, null, null, null, 1, 20, "createdAt", true);
        verify(invoices).search(null, null, null, null, null, null, null, 1, 20, "createdAt", true);
        verify(documents).search(null, null, null, null, null, 1, 20, "createdAt", true);
        verify(containers).search(null, 1, 20, "createdAt", true);
        verify(terminals).search(null, null, null, 1, 20, "createdAt", true);
    }

    @Test
    void driverRecordsDefaultToNewestFirst() throws Exception {
        var contacts = mock(DriverEmergencyContactService.class);
        var dependents = mock(DriverDependentService.class);
        var licenses = mock(DriverLicenseService.class);
        var healthChecks = mock(DriverHealthCheckService.class);
        var certifications = mock(DriverCertificationService.class);
        var accidents = mock(DriverAccidentService.class);
        var violations = mock(DriverViolationService.class);

        when(contacts.list(ID, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(dependents.list(ID, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(licenses.list(ID, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(healthChecks.list(ID, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(certifications.list(ID, 1, 20, "createdAt", true)).thenReturn(emptyPage());
        when(accidents.list(ID, 1, 20, "accidentDateTime", true)).thenReturn(emptyPage());
        when(violations.list(ID, 1, 20, "violationDate", true)).thenReturn(emptyPage());

        var mvc = MockMvcBuilders.standaloneSetup(
                        new DriverEmergencyContactController(contacts),
                        new DriverDependentController(dependents),
                        new DriverLicenseController(licenses),
                        new DriverHealthCheckController(healthChecks),
                        new DriverCertificationController(certifications),
                        new DriverAccidentController(accidents),
                        new DriverViolationController(violations))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        for (String path : List.of(
                "/api/drivers/" + ID + "/emergency-contacts",
                "/api/drivers/" + ID + "/dependents",
                "/api/drivers/" + ID + "/licenses",
                "/api/drivers/" + ID + "/health-checks",
                "/api/drivers/" + ID + "/certifications",
                "/api/drivers/" + ID + "/accidents",
                "/api/drivers/" + ID + "/violations")) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }

        verify(contacts).list(ID, 1, 20, "createdAt", true);
        verify(dependents).list(ID, 1, 20, "createdAt", true);
        verify(licenses).list(ID, 1, 20, "createdAt", true);
        verify(healthChecks).list(ID, 1, 20, "createdAt", true);
        verify(certifications).list(ID, 1, 20, "createdAt", true);
        verify(accidents).list(ID, 1, 20, "accidentDateTime", true);
        verify(violations).list(ID, 1, 20, "violationDate", true);
    }

    @Test
    void timelineRolesPayrollAndPoliciesUseNewestFirstWhileTripStopsStayInSequenceOrder() throws Exception {
        var timelineService = mock(LoadTimelineService.class);
        when(timelineService.getTimeline(eq(ID), any(Pageable.class)))
                .thenReturn(new LoadTimelineResponse(ID, "1", "PLANNED", List.of(), null));

        var payPolicyService = mock(DriverPayPolicyService.class);
        when(payPolicyService.list(any(Pageable.class))).thenAnswer(inv -> Page.empty(inv.getArgument(0)));

        var fleetHistoryService = mock(FleetHistoryService.class);
        when(fleetHistoryService.policies(any(Pageable.class))).thenAnswer(inv -> Page.empty(inv.getArgument(0)));

        var scheduling = mock(PayrollPaymentSchedulingService.class);
        when(scheduling.list(eq(ID), any(Pageable.class))).thenAnswer(inv -> Page.empty(inv.getArgument(1)));

        var tripExecution = mock(TripExecutionService.class);
        when(tripExecution.getTripStops(eq(ID), any(Pageable.class))).thenAnswer(inv -> Page.empty(inv.getArgument(1)));

        var roleRepo = mock(TenantRoleRepository.class);
        when(roleRepo.findAll(any(Pageable.class))).thenAnswer(inv -> Page.empty(inv.getArgument(0)));
        var roleService = new RoleService(roleRepo);

        var mvc = MockMvcBuilders.standaloneSetup(
                        new LoadTimelineController(timelineService),
                        new DriverPayPolicyController(payPolicyService),
                        new FleetHistoryController(fleetHistoryService, mock(CurrentUserService.class)),
                        new PayrollPaymentController(
                                scheduling,
                                mock(PayrollPaymentDispatchService.class),
                                mock(PayrollManualBankReconciliationService.class),
                                mock(PayrollNoPaymentDispositionService.class),
                                mock(CurrentUserService.class)),
                        new TripExecutionController(tripExecution),
                        new RoleController(roleService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(get("/api/loads/" + ID + "/timeline")).andExpect(status().isOk());
        mvc.perform(get("/api/driver-pay-policies")).andExpect(status().isOk());
        mvc.perform(get("/api/fleet/policies")).andExpect(status().isOk());
        mvc.perform(get("/api/payroll/items/" + ID + "/payments")).andExpect(status().isOk());
        mvc.perform(get("/api/trips/" + ID + "/stops")).andExpect(status().isOk());
        mvc.perform(get("/api/roles")).andExpect(status().isOk());

        var timelinePageable = ArgumentCaptor.forClass(Pageable.class);
        verify(timelineService).getTimeline(eq(ID), timelinePageable.capture());
        assertThat(timelinePageable
                        .getValue()
                        .getSort()
                        .getOrderFor("occurredAt")
                        .getDirection())
                .isEqualTo(Sort.Direction.DESC);

        var payPolicyPageable = ArgumentCaptor.forClass(Pageable.class);
        verify(payPolicyService).list(payPolicyPageable.capture());
        assertThat(payPolicyPageable
                        .getValue()
                        .getSort()
                        .getOrderFor("effectiveFrom")
                        .getDirection())
                .isEqualTo(Sort.Direction.DESC);

        var fleetPageable = ArgumentCaptor.forClass(Pageable.class);
        verify(fleetHistoryService).policies(fleetPageable.capture());
        assertThat(fleetPageable.getValue().getSort().getOrderFor("publishedAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);

        var paymentPageable = ArgumentCaptor.forClass(Pageable.class);
        verify(scheduling).list(eq(ID), paymentPageable.capture());
        assertThat(paymentPageable
                        .getValue()
                        .getSort()
                        .getOrderFor("scheduledAt")
                        .getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(paymentPageable
                        .getValue()
                        .getSort()
                        .getOrderFor("attemptNumber")
                        .getDirection())
                .isEqualTo(Sort.Direction.DESC);

        var stopsPageable = ArgumentCaptor.forClass(Pageable.class);
        verify(tripExecution).getTripStops(eq(ID), stopsPageable.capture());
        assertThat(stopsPageable.getValue().getSort().getOrderFor("order").getDirection())
                .isEqualTo(Sort.Direction.ASC);

        var rolePageable = ArgumentCaptor.forClass(Pageable.class);
        verify(roleRepo).findAll(rolePageable.capture());
        assertThat(rolePageable.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    private static <T> PagedResponse<T> emptyPage() {
        return new PagedResponse<>(List.of(), 0, 0, 1, 20, false);
    }
}
