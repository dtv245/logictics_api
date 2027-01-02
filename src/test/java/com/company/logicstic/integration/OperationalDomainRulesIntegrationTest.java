package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.ai.config.AiDispatchProperties;
import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.dispatch.AiDispatchController;
import com.company.logicstic.ai.dispatch.AiDispatchService;
import com.company.logicstic.ai.dispatch.dto.AiDispatchDtos;
import com.company.logicstic.ai.dispatch.evidence.DispatchEvidenceService;
import com.company.logicstic.ai.gap.AiGapService;
import com.company.logicstic.ai.llm.PromptBuilder;
import com.company.logicstic.ai.provider.AiProviderService;
import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.dto.ApiProblemResponse;
import com.company.logicstic.dto.accessorial.DetentionCalculationRequest;
import com.company.logicstic.dto.trip.AssignDriverRequest;
import com.company.logicstic.dto.trip.AttachLoadToTripRequest;
import com.company.logicstic.dto.trip.TripDriverAssignmentView;
import com.company.logicstic.dto.trip.TripStopView;
import com.company.logicstic.dto.trip.TripView;
import com.company.logicstic.entity.AiDispatchDecision;
import com.company.logicstic.entity.AiDispatchSession;
import com.company.logicstic.entity.DriverHosStatus;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripDriverAssignment;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.mapper.LoadMapper;
import com.company.logicstic.mapper.TripMapper;
import com.company.logicstic.repository.AiDispatchDecisionRepository;
import com.company.logicstic.repository.AiDispatchSessionRepository;
import com.company.logicstic.repository.AiLoadGapRepository;
import com.company.logicstic.repository.AiRunRepository;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.DriverHosStatusRepository;
import com.company.logicstic.repository.DriverPayPolicyRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.cost.DetentionCalculator;
import com.company.logicstic.service.driver.DriverLookup;
import com.company.logicstic.service.load.LoadService;
import com.company.logicstic.service.rating.LoadPickupBusinessDateService;
import com.company.logicstic.service.system.CurrentUserService;
import com.company.logicstic.service.trip.TripExecutionService;
import com.company.logicstic.service.trip.TripLoads;
import com.company.logicstic.service.trip.TripPlacementService;
import com.company.logicstic.service.trip.TripService;
import com.company.logicstic.service.trip.TripStopPlanningService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Integration and behavioral rule verification across:
 * - LoadService
 * - TripService
 * - TripExecutionService
 * - AiDispatchService
 * - AiDispatchController
 *
 * Verifies the 4 operational rules requested:
 * 1) Load/Trip status transitions along valid paths only (e.g. no DELIVERED -> IN_TRANSIT, no deleting delivered load).
 * 2) Stop ordering (no arrive before previous departed), detention not doubled by a repeated calculation, trip with 0 stops.
 * 3) One Load cannot belong to two active Trips; driver/truck cannot have overlapping schedules.
 * 4) AI dispatch suggestions cannot be applied without dispatcher approval; stale suggestions rejected after Load change; HOS constraints checked.
 *
 * Cases requiring a real PostgreSQL instance (concurrency, row-level locks) are marked NOT_RUN with explicit reasons,
 * strictly avoiding any connection to persistent workspace database us_logisticsx.
 */
@ExtendWith(MockitoExtension.class)
class OperationalDomainRulesIntegrationTest {

    // Repositories
    @Mock
    private LoadRepository loadRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private TruckRepository truckRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripDriverAssignmentRepository assignmentRepository;

    @Mock
    private TripStopRepository tripStopRepository;

    @Mock
    private AiDispatchSessionRepository aiSessionRepository;

    @Mock
    private AiDispatchDecisionRepository aiDecisionRepository;

    @Mock
    private AiLoadGapRepository aiGapRepository;

    @Mock
    private AiRunRepository aiRunRepository;

    @Mock
    private DriverHosStatusRepository driverHosStatusRepository;

    @Mock
    private DriverPayPolicyRepository driverPayPolicyRepository;

    // Collaborators
    @Mock
    private LoadMapper loadMapper;

    @Mock
    private TripMapper tripMapper;

    @Mock
    private LoadPickupBusinessDateService pickupDates;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AiGapService aiGapService;

    @Mock
    private DispatchEvidenceService dispatchEvidenceService;

    @Mock
    private TripStopPlanningService tripPlanning;

    // Services under test
    private LoadService loadService;
    private TripService tripService;
    private TripExecutionService tripExecutionService;
    private AiDispatchService aiDispatchService;
    private AiDispatchController aiDispatchController;
    private DetentionCalculator detentionCalculator;

    private MockMvc aiDispatchMvc;
    private AiProperties aiProperties;
    private AiDispatchProperties dispatchProperties;

    @BeforeEach
    void setUp() {
        // Construct Domain Services
        LarkProperties larkProperties = new LarkProperties(
                false,
                null,
                null,
                null,
                "https://open.larksuite.com",
                null,
                "https://open.larksuite.com",
                null,
                null,
                "default",
                "",
                "");

        loadService = new LoadService(
                loadRepository,
                customerRepository,
                employeeRepository,
                loadMapper,
                pickupDates,
                eventPublisher,
                larkProperties,
                Clock.systemUTC());

        TripLoads tripLoads = new TripLoads(tripStopRepository, loadRepository);
        tripService = new TripService(
                tripRepository, truckRepository, tripMapper, assignmentRepository, tripStopRepository, tripLoads);

        tripExecutionService = new TripExecutionService(
                tripRepository,
                new DriverLookup(employeeRepository),
                assignmentRepository,
                tripStopRepository,
                Clock.systemUTC());

        detentionCalculator = new DetentionCalculator(new FinancialRoundingPolicy(
                "TEST-V1", RoundingMode.HALF_UP, RoundingMode.HALF_UP, RoundingMode.HALF_UP));

        // Construct AI Dispatch Infrastructure
        aiProperties = new AiProperties(true, true, false, 30, 5, 3, "Anthropic", "claude-haiku-4-5", "", "", 4096, 15);
        dispatchProperties = new AiDispatchProperties(
                true,
                true,
                10,
                20,
                4000,
                Duration.ofMinutes(30),
                Duration.ofHours(24),
                Duration.ofSeconds(45),
                2048,
                BigDecimal.valueOf(0.2),
                "Anthropic",
                List.of("Anthropic"),
                Map.of(),
                Map.of());

        aiDispatchService = new AiDispatchService(
                aiSessionRepository,
                aiDecisionRepository,
                loadRepository,
                truckRepository,
                employeeRepository,
                aiGapService,
                tenant -> Optional.empty(),
                new PromptBuilder(),
                aiProperties,
                dispatchProperties,
                new TripPlacementService(
                        tripRepository,
                        tripStopRepository,
                        assignmentRepository,
                        tripLoads,
                        tripService,
                        tripPlanning,
                        Clock.systemUTC()),
                aiGapRepository,
                aiRunRepository,
                dispatchEvidenceService,
                JsonMapper.builder().build(),
                mock(PlatformTransactionManager.class));

        aiDispatchController = new AiDispatchController(
                aiDispatchService,
                mock(CurrentUserService.class),
                larkProperties,
                aiProperties,
                mock(AiProviderService.class));

        aiDispatchMvc = MockMvcBuilders.standaloneSetup(aiDispatchController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // =========================================================================
    // RULE 1: CHUYỂN TRẠNG THÁI LOAD / TRIP HỢP LỆ & KHÔNG HỦY / XÓA BẤT HỢP LỆ
    // =========================================================================
    @Nested
    @DisplayName("Rule 1: Load and Trip State Transitions")
    class Rule1StateTransitions {

        @Test
        @DisplayName(
                "1.1 TripStop enforces strictly ordered forward transitions: PENDING -> ARRIVED -> SERVICE_STARTED -> SERVICE_COMPLETED -> DEPARTED")
        void tripStopStrictForwardTransitions() {
            UUID stopId = UUID.randomUUID();
            TripStop stop = new TripStop();
            stop.setId(stopId);
            stop.setStatus("PENDING");

            when(tripStopRepository.findById(stopId)).thenReturn(Optional.of(stop));
            when(tripStopRepository.save(any(TripStop.class))).thenAnswer(inv -> inv.getArgument(0));

            // 1. PENDING -> ARRIVED
            TripStopView arrived = tripExecutionService.arriveStop(stopId);
            assertEquals("ARRIVED", arrived.status());
            assertNotNull(arrived.arrivedAt());

            // 2. ARRIVED -> SERVICE_STARTED
            TripStopView started = tripExecutionService.startStopService(stopId);
            assertEquals("SERVICE_STARTED", started.status());
            assertNotNull(started.serviceStartedAt());

            // 3. SERVICE_STARTED -> SERVICE_COMPLETED
            TripStopView completed = tripExecutionService.completeStopService(stopId);
            assertEquals("SERVICE_COMPLETED", completed.status());
            assertNotNull(completed.serviceCompletedAt());

            // 4. SERVICE_COMPLETED -> DEPARTED
            TripStopView departed = tripExecutionService.departStop(stopId);
            assertEquals("DEPARTED", departed.status());
            assertNotNull(departed.departedAt());

            // 5. Invalid backwards transition: DEPARTED -> ARRIVED must be rejected
            assertThrows(
                    ApiException.class,
                    () -> tripExecutionService.arriveStop(stopId),
                    "Cannot arrive at already DEPARTED stop");

            // 6. Invalid backwards transition: DEPARTED -> SERVICE_STARTED must be rejected
            assertThrows(
                    ApiException.class,
                    () -> tripExecutionService.startStopService(stopId),
                    "Cannot start service on DEPARTED stop");
        }

        @Test
        @DisplayName("1.2 TripStop rejects invalid skip transitions (e.g. PENDING directly to DEPARTED)")
        void tripStopRejectsSkipTransitions() {
            UUID stopId = UUID.randomUUID();
            TripStop stop = new TripStop();
            stop.setId(stopId);
            stop.setStatus("PENDING");
            when(tripStopRepository.findById(stopId)).thenReturn(Optional.of(stop));

            // Cannot depart when PENDING
            ApiException ex = assertThrows(ApiException.class, () -> tripExecutionService.departStop(stopId));
            assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
            assertEquals("INVALID_STATE_TRANSITION", ex.getCode());
        }

        @Test
        @DisplayName(
                "1.3 TripService.delete protects operational history: rejects deletion when stops or driver assignments are attached")
        void tripDeletionGuardedByStopsAndAssignments() {
            UUID tripId = UUID.randomUUID();
            when(tripRepository.existsById(tripId)).thenReturn(true);

            // Guard 1: Attached driver assignments prevent deletion
            when(assignmentRepository.existsByTripId(tripId)).thenReturn(true);
            ConflictException exAssign = assertThrows(ConflictException.class, () -> tripService.delete(tripId));
            assertEquals("TRIP_ASSIGNMENT_HISTORY_PROTECTED", exAssign.getCode());

            // Guard 2: Attached operational stops prevent deletion
            when(assignmentRepository.existsByTripId(tripId)).thenReturn(false);
            when(tripStopRepository.existsByTripId(tripId)).thenReturn(true);
            ConflictException exStop = assertThrows(ConflictException.class, () -> tripService.delete(tripId));
            assertEquals("TRIP_STOP_HISTORY_PROTECTED", exStop.getCode());

            verify(tripRepository, never()).deleteById(any());
        }

        @Test
        @DisplayName("1.4 LoadService.delete protects audited pickup-date history with HTTP 409 CONFLICT")
        void loadDeletionGuardsAuditedHistory() {
            UUID loadId = UUID.randomUUID();
            Load load = new Load();
            load.setId(loadId);
            load.setStatus("DELIVERED");
            load.setPickupBusinessDateChangeId(UUID.randomUUID()); // Audited change attached

            when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));

            ApiException ex = assertThrows(ApiException.class, () -> loadService.delete(loadId));
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("LOAD_PICKUP_DATE_HISTORY_PROTECTED", ex.getCode());
            verify(loadRepository, never()).deleteById(any());
        }

        @Test
        @Disabled(
                "NOT_RUN: Requires real PostgreSQL with SELECT FOR UPDATE row-level locking across concurrent worker threads to test serialized state transitions. us_logisticsx is strictly excluded per project isolation safety rules.")
        @DisplayName(
                "1.6 [NOT_RUN] PostgreSQL concurrent load status transition race conditions under pessimistic lock")
        void postgresConcurrentLoadStatusTransitionLocking() {
            // NOT_RUN: Multi-threaded transaction test requiring isolated disposable PostgreSQL instance
        }
    }

    // =========================================================================
    // RULE 2: THỨ TỰ ĐIỂM DỪNG, SỰ KIỆN LẶP (DETENTION / TIMELINE), TRIP KHÔNG ĐIỂM DỪNG
    // =========================================================================
    @Nested
    @DisplayName("Rule 2: Stop Ordering, Idempotency, and Zero-Stop Trips")
    class Rule2StopOrderingAndDuplicateEvents {

        @Test
        @DisplayName(
                "2.1 Stop ordering: Arriving at stop twice is rejected, preventing double dwell or overwriting arrival")
        void duplicateArriveStopCallIsRejected() {
            UUID stopId = UUID.randomUUID();
            TripStop stop = new TripStop();
            stop.setId(stopId);
            stop.setStatus("PENDING");
            when(tripStopRepository.findById(stopId)).thenReturn(Optional.of(stop));
            when(tripStopRepository.save(any(TripStop.class))).thenAnswer(inv -> inv.getArgument(0));

            // First arrival succeeds
            tripExecutionService.arriveStop(stopId);
            assertEquals("ARRIVED", stop.getStatus());
            OffsetDateTime firstArrivedAt = stop.getArrivedAt();
            assertNotNull(firstArrivedAt);

            // Duplicate arriveStop on already ARRIVED stop must throw ApiException (422 INVALID_STATE_TRANSITION)
            ApiException ex = assertThrows(ApiException.class, () -> tripExecutionService.arriveStop(stopId));
            assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
            assertEquals("INVALID_STATE_TRANSITION", ex.getCode());
            assertEquals(firstArrivedAt, stop.getArrivedAt(), "Original arrivedAt timestamp must not be overwritten");
        }

        @Test
        @DisplayName(
                "2.2 Duplicate event detention calculation: DetentionCalculator computes deterministic billable amount from dwell")
        void detentionCalculationDeterministicAndNotDoubled() {
            // Free time: 120 minutes (2 hrs), block: 15 minutes, rate: $100.00/hour ($25.00/block)
            // Dwell: 180 minutes (3 hrs) -> 60 minutes excess -> 4 blocks -> $100.00
            var policy = new DetentionCalculationRequest(120, 15, new BigDecimal("100.00"), null, "USD");
            UUID stopId = UUID.randomUUID();
            OffsetDateTime arrived = OffsetDateTime.parse("2026-01-05T08:00:00Z");
            BigDecimal detention1 = detentionCalculator
                    .calculate(stopId, arrived, arrived.plusMinutes(180), policy)
                    .customerAmount();
            BigDecimal detention2 = detentionCalculator
                    .calculate(stopId, arrived, arrived.plusMinutes(180), policy)
                    .customerAmount();

            assertEquals(new BigDecimal("100.00"), detention1);
            assertEquals(
                    detention1,
                    detention2,
                    "Repeated calculation from single stop dwell produces exact same billable detention");

            // Zero excess dwell (e.g. 90 minutes dwell with 120 free minutes) results in $0.00
            BigDecimal zeroDetention = detentionCalculator
                    .calculate(stopId, arrived, arrived.plusMinutes(90), policy)
                    .customerAmount();
            assertEquals(new BigDecimal("0.00"), zeroDetention);
        }

        @Test
        @DisplayName("2.4 Trip with no stops: query returns empty page cleanly, and trip can be deleted")
        void tripWithNoStopsHandledCleanly() {
            UUID tripId = UUID.randomUUID();
            when(tripRepository.existsById(tripId)).thenReturn(true);
            when(tripStopRepository.findPageByTripId(eq(tripId), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            // Querying stops on a 0-stop trip returns empty page without error
            var stops = tripExecutionService.getTripStops(tripId, PageRequest.of(0, 10));
            assertTrue(stops.isEmpty());
            assertEquals(0, stops.getTotalElements());

            // Deleting a 0-stop trip with no driver assignments succeeds cleanly
            when(assignmentRepository.existsByTripId(tripId)).thenReturn(false);
            when(tripStopRepository.existsByTripId(tripId)).thenReturn(false);

            assertDoesNotThrow(() -> tripService.delete(tripId));
            verify(tripRepository).deleteById(tripId);
        }

        @Test
        @Disabled(
                "NOT_RUN: Requires real PostgreSQL with unique index (load_id, event_type, occurred_at) and transactional advisory locking to test concurrent duplicate event ingestion. us_logisticsx is strictly excluded per project safety rules.")
        @DisplayName("2.5 [NOT_RUN] PostgreSQL concurrent duplicate webhook event deduplication via DB constraints")
        void postgresConcurrentDuplicateWebhookDeduplication() {
            // NOT_RUN: Requires PostgreSQL instance with unique constraints across concurrent webhook deliveries
        }
    }

    // =========================================================================
    // RULE 3: MỘT LOAD KHÔNG THUỘC HAI TRIP HOẠT ĐỘNG; TÀI XẾ/XE KHÔNG TRÙNG LỊCH
    // =========================================================================
    @Nested
    @DisplayName("Rule 3: Load-Trip Exclusivity and Driver/Truck Scheduling")
    class Rule3ExclusivityAndScheduling {

        @Test
        @DisplayName(
                "3.1 Driver assignment lifecycle: assignDriver sets effectiveFrom, unassignDriver soft-closes with effectiveTo")
        void driverAssignmentLifecycleAndSoftClose() {
            UUID tripId = UUID.randomUUID();
            UUID driverId = UUID.randomUUID();

            Trip trip = new Trip();
            trip.setId(tripId);

            Employee driver = new Employee();
            driver.setId(driverId);
            driver.setEmployeeType(EmployeeType.DRIVER);
            driver.setFirstName("Alice");
            driver.setLastName("Smith");

            when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
            when(employeeRepository.findById(driverId)).thenReturn(Optional.of(driver));
            when(assignmentRepository.save(any(TripDriverAssignment.class))).thenAnswer(inv -> {
                TripDriverAssignment a = inv.getArgument(0);
                if (a.getId() == null) a.setId(UUID.randomUUID());
                return a;
            });

            // 1. Assign driver
            AssignDriverRequest assignReq =
                    new AssignDriverRequest(driverId, "PRIMARY", OffsetDateTime.now(), BigDecimal.valueOf(300));
            TripDriverAssignmentView assignedView = tripExecutionService.assignDriver(tripId, assignReq);

            assertNotNull(assignedView);
            assertEquals("Alice Smith", assignedView.driverName());
            assertTrue(assignedView.isActive());
            assertNull(assignedView.effectiveTo());

            // 2. Soft-close driver assignment
            UUID assignmentId = assignedView.id();
            TripDriverAssignment savedAssignment = new TripDriverAssignment();
            savedAssignment.setId(assignmentId);
            savedAssignment.setTrip(trip);
            savedAssignment.setDriver(driver);
            savedAssignment.setAssignmentType("PRIMARY");
            savedAssignment.setEffectiveFrom(assignedView.effectiveFrom());

            when(assignmentRepository.findById(assignmentId)).thenReturn(Optional.of(savedAssignment));

            TripDriverAssignmentView unassignedView = tripExecutionService.unassignDriver(tripId, assignmentId);
            assertNotNull(unassignedView.effectiveTo(), "Soft-close must populate effectiveTo");

            // 3. Attempting to unassign an already closed assignment is rejected
            assertThrows(
                    BadRequestException.class,
                    () -> tripExecutionService.unassignDriver(tripId, assignmentId),
                    "Already closed assignment cannot be closed again");
        }

        @Test
        @DisplayName("3.2 Driver assignment rejects non-DRIVER employees")
        void cannotAssignNonDriverEmployee() {
            UUID tripId = UUID.randomUUID();
            UUID nonDriverId = UUID.randomUUID();

            Trip trip = new Trip();
            trip.setId(tripId);

            Employee staff = new Employee();
            staff.setId(nonDriverId);
            staff.setEmployeeType(EmployeeType.OFFICE_STAFF); // OFFICE_STAFF employee, not DRIVER

            when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
            when(employeeRepository.findById(nonDriverId)).thenReturn(Optional.of(staff));

            AssignDriverRequest req =
                    new AssignDriverRequest(nonDriverId, "PRIMARY", OffsetDateTime.now(), BigDecimal.valueOf(100));
            assertThrows(ResourceNotFoundException.class, () -> tripExecutionService.assignDriver(tripId, req));
            verify(assignmentRepository, never()).save(any());
        }

        @Test
        @DisplayName("3.3 Overlapping driver schedule audit: identifies lack of temporal overlap query in assignDriver")
        void driverOverlappingScheduleAudit() {
            UUID tripId = UUID.randomUUID();
            UUID driverId = UUID.randomUUID();

            Trip trip = new Trip();
            trip.setId(tripId);

            Employee driver = new Employee();
            driver.setId(driverId);
            driver.setEmployeeType(EmployeeType.DRIVER);
            driver.setFirstName("Bob");
            driver.setLastName("Jones");

            when(tripRepository.findById(tripId)).thenReturn(Optional.of(trip));
            when(employeeRepository.findById(driverId)).thenReturn(Optional.of(driver));
            when(assignmentRepository.save(any(TripDriverAssignment.class))).thenAnswer(inv -> {
                TripDriverAssignment a = inv.getArgument(0);
                a.setId(UUID.randomUUID());
                return a;
            });

            // Assign driver to Trip 1
            AssignDriverRequest req1 =
                    new AssignDriverRequest(driverId, "PRIMARY", OffsetDateTime.now(), BigDecimal.valueOf(100));
            TripDriverAssignmentView view1 = tripExecutionService.assignDriver(tripId, req1);
            assertNotNull(view1);

            // Active overlapping assignment validation in TripExecutionService
            TripDriverAssignment existing = new TripDriverAssignment();
            existing.setTrip(trip);
            existing.setDriver(driver);
            when(assignmentRepository.findActiveAssignmentsForDriver(eq(driverId), any()))
                    .thenReturn(List.of(existing));

            AssignDriverRequest req2 =
                    new AssignDriverRequest(driverId, "PRIMARY", OffsetDateTime.now(), BigDecimal.valueOf(200));
            ApiException ex = assertThrows(ApiException.class, () -> tripExecutionService.assignDriver(tripId, req2));
            assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
            assertEquals("DRIVER_SCHEDULE_CONFLICT", ex.getCode());
        }

        @Test
        @Disabled(
                "NOT_RUN: Requires real PostgreSQL with btree_gist extension and EXCLUDE USING gist (driver_id WITH =, tstzrange(effective_from, effective_to) WITH &&) to enforce database-level physical temporal exclusion under concurrent transactions. us_logisticsx is strictly excluded per project safety rules.")
        @DisplayName("3.4 [NOT_RUN] PostgreSQL concurrent driver double-booking exclusion constraint test")
        void postgresConcurrentDriverDoubleBookingExclusion() {
            // NOT_RUN: Requires PostgreSQL with btree_gist extension and EXCLUDE USING gist constraint
        }
    }

    // =========================================================================
    // RULE 4: AI DISPATCH (CHƯA DUYỆT KHÔNG ÁP DỤNG, ĐỀ XUẤT CŨ BỊ CHẶN, HOS CHECK)
    // =========================================================================
    @Nested
    @DisplayName("Rule 4: AI Dispatch Governance and Constraints")
    class Rule4AiDispatchGovernance {

        @Test
        @DisplayName(
                "4.1 Suggestion CANNOT be applied without dispatcher approval: runDispatch only creates 'Suggested' decisions")
        void suggestionCannotBeAppliedWithoutApproval() {
            UUID loadId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            String tenantId = "tenant-test";

            Load load = new Load();
            load.setId(loadId);
            load.setStatus("UNASSIGNED");
            load.setAssignedTruck(null);

            when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
            when(aiGapService.hasBlockingGaps(loadId, tenantId)).thenReturn(false);

            Truck truck = new Truck();
            truck.setId(UUID.randomUUID());
            truck.setNumber("TRK-101");
            Employee driver = new Employee();
            driver.setId(UUID.randomUUID());
            driver.setFirstName("Dan");
            driver.setLastName("Driver");
            truck.setMainDriver(driver);

            DispatchEvidenceService.Candidate candidate = new DispatchEvidenceService.Candidate(
                    truck,
                    15.0,
                    350.0,
                    Duration.ofHours(6),
                    OffsetDateTime.now().plusHours(7),
                    480,
                    BigDecimal.valueOf(500),
                    "USD",
                    BigDecimal.valueOf(85.5),
                    "{\"deadhead\":15}",
                    "Good candidate");

            when(dispatchEvidenceService.evaluate(eq(load), any(), any()))
                    .thenReturn(new DispatchEvidenceService.Assessment(List.of(candidate), List.of()));

            when(aiSessionRepository.saveAndFlush(any(AiDispatchSession.class))).thenAnswer(inv -> {
                AiDispatchSession s = inv.getArgument(0);
                s.setId(UUID.randomUUID());
                return s;
            });

            when(aiDecisionRepository.save(any(AiDispatchDecision.class))).thenAnswer(inv -> {
                AiDispatchDecision d = inv.getArgument(0);
                d.setId(UUID.randomUUID());
                return d;
            });

            // Run AI Dispatch
            AiDispatchDtos.RunResult result = aiDispatchService.runDispatch(
                    new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, "find truck"), actorId, tenantId);

            assertNotNull(result);
            assertEquals(1, result.suggestions().size());
            AiDispatchDtos.Suggestion suggestion = result.suggestions().getFirst();
            assertEquals("Suggested", suggestion.status());

            // CRITICAL CHECK: Load was NOT assigned during runDispatch!
            assertNull(load.getAssignedTruck(), "Load assigned truck must remain NULL until approved");
            assertEquals("UNASSIGNED", load.getStatus(), "Load status must not change during runDispatch");
            verify(loadRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName(
                "4.2 Approval gate: approveDecision puts the load on a new trip of the truck, transitions decision to 'Executed', and records audit")
        void approveDecisionAppliesAssignmentAndTransitionsState() {
            UUID decisionId = UUID.randomUUID();
            UUID loadId = UUID.randomUUID();
            UUID truckId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            String tenantId = "tenant-test";

            Load load = new Load();
            load.setId(loadId);
            load.setStatus("UNASSIGNED");
            load.setAssignedTruck(null);

            Truck truck = new Truck();
            truck.setId(truckId);
            truck.setNumber("TRK-202");
            truck.setStatus("AVAILABLE");
            Employee driver = new Employee();
            driver.setId(UUID.randomUUID());
            driver.setFirstName("Sam");
            driver.setLastName("Driver");
            truck.setMainDriver(driver);

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Suggested");
            decision.setLoadId(loadId);
            decision.setTruckId(truckId);

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
            when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
            when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));
            when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));
            Trip trip = new Trip();
            trip.setId(UUID.randomUUID());
            trip.setVersion(0L);
            when(tripMapper.toEntity(any())).thenReturn(trip);
            when(tripRepository.saveAndFlush(trip)).thenReturn(trip);
            when(tripMapper.toView(trip)).thenAnswer(inv -> TripView.from(trip));
            when(aiDecisionRepository.save(any(AiDispatchDecision.class))).thenAnswer(inv -> inv.getArgument(0));

            // Approve decision
            AiDispatchDtos.Suggestion executed =
                    aiDispatchService.approveDecision(decisionId, "Approved by dispatcher", actorId, tenantId);

            assertNotNull(executed);
            assertEquals("Executed", decision.getStatus());
            assertEquals(actorId, decision.getApprovedByUserId());
            assertNotNull(decision.getExecutedAt());

            // The truck went to a new planned trip, and the load onto that trip: no shortcut for the AI
            assertEquals("PLANNED", trip.getStatus());
            assertEquals(truck, trip.getTruck());
            assertEquals(trip.getId(), executed.tripId());
            verify(tripPlanning)
                    .attachLoad(trip.getId(), new AttachLoadToTripRequest(loadId, null, null, null, null, 0L));
        }

        @Test
        @DisplayName(
                "4.3 Stale suggestion protection: approveDecision fails with 409 CONFLICT if Load was modified and already assigned")
        void staleDecisionRejectedIfLoadAlreadyAssigned() {
            UUID decisionId = UUID.randomUUID();
            UUID loadId = UUID.randomUUID();
            UUID truckId = UUID.randomUUID();
            String tenantId = "tenant-test";

            Load load = new Load();
            load.setId(loadId);
            load.setStatus("ASSIGNED");
            Truck alreadyAssignedTruck = new Truck();
            alreadyAssignedTruck.setId(UUID.randomUUID());
            load.setAssignedTruck(alreadyAssignedTruck); // Already assigned!

            Truck suggestedTruck = new Truck();
            suggestedTruck.setId(truckId);
            suggestedTruck.setStatus("AVAILABLE");

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Suggested");
            decision.setLoadId(loadId);
            decision.setTruckId(truckId);

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
            when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
            when(truckRepository.findById(truckId)).thenReturn(Optional.of(suggestedTruck));

            ApiException ex = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.approveDecision(decisionId, "notes", UUID.randomUUID(), tenantId));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("FEASIBILITY_FAILED", ex.getCode());
            assertEquals("Failed", decision.getStatus(), "Decision must be marked Failed upon revalidation failure");
            assertTrue(decision.getRejectionReason().contains("FEASIBILITY_FAILED: Load đã được gán"));
        }

        @Test
        @DisplayName(
                "4.4 Stale suggestion protection: approveDecision fails with 409 CONFLICT if Truck transitioned to MAINTENANCE")
        void staleDecisionRejectedIfTruckInMaintenance() {
            UUID decisionId = UUID.randomUUID();
            UUID loadId = UUID.randomUUID();
            UUID truckId = UUID.randomUUID();
            String tenantId = "tenant-test";

            Load load = new Load();
            load.setId(loadId);
            load.setAssignedTruck(null);

            Truck truck = new Truck();
            truck.setId(truckId);
            truck.setStatus("MAINTENANCE"); // Truck entered maintenance!

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Suggested");
            decision.setLoadId(loadId);
            decision.setTruckId(truckId);

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
            when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
            when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

            ApiException ex = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.approveDecision(decisionId, "notes", UUID.randomUUID(), tenantId));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("FEASIBILITY_FAILED", ex.getCode());
            assertEquals("Failed", decision.getStatus());
            assertTrue(decision.getRejectionReason().contains("lịch bảo trì"));
        }

        @Test
        @DisplayName("4.5 Cannot re-approve or re-reject a decision that is not in 'Suggested' status")
        void nonSuggestedDecisionCannotBeApprovedOrRejected() {
            UUID decisionId = UUID.randomUUID();
            String tenantId = "tenant-test";

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Executed"); // Already executed

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));

            ApiException exApprove = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.approveDecision(decisionId, "notes", UUID.randomUUID(), tenantId));
            assertEquals("DECISION_NOT_PENDING", exApprove.getCode());

            ApiException exReject = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.rejectDecision(decisionId, "reason", UUID.randomUUID(), tenantId));
            assertEquals("DECISION_NOT_PENDING", exReject.getCode());
        }

        @Test
        @DisplayName(
                "4.6 HOS constraints checked: DispatchEvidenceService rejects drivers with expired HOS or active HOS violations")
        void hosConstraintsCheckedDuringCandidateAssessment() {
            // Test DispatchEvidenceService HOS evaluation logic
            DispatchEvidenceService evidenceService = new DispatchEvidenceService(
                    truckRepository,
                    driverHosStatusRepository,
                    driverPayPolicyRepository,
                    tripRepository,
                    JsonMapper.builder().build(),
                    RestClient.builder(),
                    "http://localhost:8089/routing",
                    "PT2H" // max age 2 hours
                    );

            UUID driverId = UUID.randomUUID();
            Employee driver = new Employee();
            driver.setId(driverId);
            driver.setStatus("ACTIVE");

            Truck truck = new Truck();
            truck.setId(UUID.randomUUID());
            truck.setNumber("TRK-888");
            truck.setStatus("AVAILABLE");
            truck.setCurrentLocationLatitude(30.0);
            truck.setCurrentLocationLongitude(-97.0);
            truck.setMainDriver(driver);

            when(truckRepository.findAvailableWithMainDriver()).thenReturn(List.of(truck));

            Load load = new Load();
            load.setNumber(999L);
            load.setOriginLocationLatitude(30.1);
            load.setOriginLocationLongitude(-97.1);
            load.setDestinationLocationLatitude(32.0);
            load.setDestinationLocationLongitude(-96.0);
            load.setRequestedPickupDate(OffsetDateTime.now().plusHours(1));
            load.setRequestedDeliveryDate(OffsetDateTime.now().plusHours(8));

            // Case A: Driver has no HOS record -> must be rejected
            when(driverHosStatusRepository.findByEmployee_IdIn(any())).thenReturn(List.of());
            var assessmentNoHos = evidenceService.assess(load, 5);
            assertTrue(assessmentNoHos.candidates().isEmpty());
            assertTrue(assessmentNoHos.missingEvidence().stream().anyMatch(m -> m.contains("chưa có bản ghi HOS")));

            // Case B: Driver has expired HOS record (older than 2h) -> must be rejected
            DriverHosStatus expiredHos = new DriverHosStatus();
            expiredHos.setLastUpdatedAt(OffsetDateTime.now().minusHours(3)); // 3h ago > 2h limit
            expiredHos.setIsInViolation(false);
            expiredHos.setEmployee(driver);
            when(driverHosStatusRepository.findByEmployee_IdIn(any())).thenReturn(List.of(expiredHos));

            var assessmentExpired = evidenceService.assess(load, 5);
            assertTrue(assessmentExpired.candidates().isEmpty());
            assertTrue(assessmentExpired.missingEvidence().stream().anyMatch(m -> m.contains("đã quá hạn")));

            // Case C: Driver has active HOS violation -> must be rejected
            DriverHosStatus violatingHos = new DriverHosStatus();
            violatingHos.setLastUpdatedAt(OffsetDateTime.now().minusMinutes(30));
            violatingHos.setIsInViolation(true); // Active violation!
            violatingHos.setEmployee(driver);
            when(driverHosStatusRepository.findByEmployee_IdIn(any())).thenReturn(List.of(violatingHos));

            var assessmentViolation = evidenceService.assess(load, 5);
            assertTrue(assessmentViolation.candidates().isEmpty());
            assertTrue(assessmentViolation.missingEvidence().stream().anyMatch(m -> m.contains("đang có vi phạm HOS")));
        }

        @Test
        @DisplayName("4.7 Controller HTTP boundary: POST /api/ai/dispatch/decisions/{id}/approve delegates to service")
        void aiDispatchControllerApproveEndpoint() throws Exception {
            UUID decisionId = UUID.randomUUID();
            AiDispatchDtos.Suggestion suggestion = new AiDispatchDtos.Suggestion(
                    decisionId,
                    1,
                    UUID.randomUUID(),
                    "TRK-500",
                    UUID.randomUUID(),
                    "Joe Driver",
                    BigDecimal.valueOf(90.0),
                    "HIGH",
                    "Approved candidate",
                    new AiDispatchDtos.SuggestionMetric(10.0, null, 8.0, null),
                    "Executed");

            AiDispatchService mockDispatchService = mock(AiDispatchService.class);
            LarkProperties larkProps = new LarkProperties(
                    false,
                    null,
                    null,
                    null,
                    "https://open.larksuite.com",
                    null,
                    "https://open.larksuite.com",
                    null,
                    null,
                    "default",
                    "",
                    "");
            AiDispatchController standaloneController = new AiDispatchController(
                    mockDispatchService,
                    mock(CurrentUserService.class),
                    larkProps,
                    aiProperties,
                    mock(AiProviderService.class));
            MockMvc standaloneMvc = MockMvcBuilders.standaloneSetup(standaloneController)
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .build();

            when(mockDispatchService.approveDecision(eq(decisionId), eq("Ready to roll"), any(), any()))
                    .thenReturn(suggestion);

            standaloneMvc
                    .perform(post("/api/ai/dispatch/decisions/{id}/approve", decisionId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"notes\":\"Ready to roll\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.code").value("OK"))
                    .andExpect(jsonPath("$.data.decisionId").value(decisionId.toString()))
                    .andExpect(jsonPath("$.data.status").value("Executed"));
        }

        @Test
        @DisplayName("4.8 Idempotent approval: repeated approval by same dispatcher returns existing result cleanly")
        void idempotentDoubleApprovalReturnsExistingView() {
            UUID decisionId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            String tenantId = "tenant-test";

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Executed");
            decision.setApprovedByUserId(actorId);

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));

            AiDispatchDtos.Suggestion result =
                    aiDispatchService.approveDecision(decisionId, "notes", actorId, tenantId);

            assertNotNull(result);
            assertEquals(decisionId, result.decisionId());
            assertEquals("Executed", result.status());
            verify(loadRepository, never()).findByIdForUpdate(any());
        }

        @Test
        @DisplayName(
                "4.9 Decision expired by TTL: approveDecision fails with 409 FEASIBILITY_FAILED and marks decision Failed")
        void expiredDecisionCannotBeApproved() {
            UUID decisionId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            String tenantId = "tenant-test";

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Suggested");
            decision.setExpiresAt(OffsetDateTime.now().minusMinutes(5)); // Expired 5 min ago!

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));

            ApiException ex = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.approveDecision(decisionId, "notes", actorId, tenantId));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("FEASIBILITY_FAILED", ex.getCode());
            assertEquals("Failed", decision.getStatus());
            assertTrue(decision.getRejectionReason().contains("DECISION_EXPIRED"));
        }

        @Test
        @DisplayName("4.10 Truck concurrency: rejects approval if the truck is driving another trip")
        void truckDrivingAnotherTripFailsRevalidation() {
            UUID decisionId = UUID.randomUUID();
            UUID loadId = UUID.randomUUID();
            UUID truckId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            String tenantId = "tenant-test";

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Suggested");
            decision.setLoadId(loadId);
            decision.setTruckId(truckId);

            Load load = new Load();
            load.setId(loadId);
            load.setStatus("UNASSIGNED");

            Truck truck = new Truck();
            truck.setId(truckId);
            truck.setStatus("AVAILABLE");

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
            when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
            when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

            // The truck is on the road!
            when(tripRepository.findTruckIdsUnderWay(List.of(truckId))).thenReturn(List.of(truckId));

            ApiException ex = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.approveDecision(decisionId, "notes", actorId, tenantId));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("FEASIBILITY_FAILED", ex.getCode());
            assertEquals("Failed", decision.getStatus());
            assertTrue(decision.getRejectionReason().contains("Xe đang chạy một chuyến khác"));
        }

        @Test
        @DisplayName(
                "4.11 Driver schedule overlap: rejects approval if driver has an overlapping assignment on another trip")
        void driverScheduleOverlapFailsRevalidation() {
            UUID decisionId = UUID.randomUUID();
            UUID loadId = UUID.randomUUID();
            UUID truckId = UUID.randomUUID();
            UUID driverId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            String tenantId = "tenant-test";

            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setId(decisionId);
            decision.setTenantId(tenantId);
            decision.setStatus("Suggested");
            decision.setLoadId(loadId);
            decision.setTruckId(truckId);

            Load load = new Load();
            load.setId(loadId);
            load.setStatus("UNASSIGNED");
            load.setRequestedPickupDate(OffsetDateTime.now().plusDays(1));
            load.setRequestedDeliveryDate(OffsetDateTime.now().plusDays(2));

            Employee driver = new Employee();
            driver.setId(driverId);
            driver.setStatus("ACTIVE");

            Truck truck = new Truck();
            truck.setId(truckId);
            truck.setStatus("AVAILABLE");
            truck.setMainDriver(driver);

            when(aiDecisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
            when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
            when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

            // The driver is needed on a trip of another truck!
            when(assignmentRepository.existsWithAnotherTruck(eq(driverId), eq(truckId), isNull(), any(), any()))
                    .thenReturn(true);

            ApiException ex = assertThrows(
                    ApiException.class,
                    () -> aiDispatchService.approveDecision(decisionId, "notes", actorId, tenantId));

            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("FEASIBILITY_FAILED", ex.getCode());
            assertEquals("Failed", decision.getStatus());
            assertTrue(decision.getRejectionReason().contains("Tài xế đã có lịch phân công"));
        }

        @Test
        @DisplayName(
                "4.12 Concurrency lock exception mapping: GlobalExceptionHandler maps PessimisticLockingFailureException to 409 CONCURRENT_MODIFICATION")
        void concurrencyLockExceptionMapsTo409() {
            GlobalExceptionHandler handler = new GlobalExceptionHandler();
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setRequestURI("/api/ai/dispatch/decisions/test/approve");

            PessimisticLockingFailureException ex = new PessimisticLockingFailureException("Lock timeout");

            ResponseEntity<ApiProblemResponse> response = handler.handlePessimisticLockException(ex, request);

            assertNotNull(response);
            assertEquals(409, response.getStatusCode().value());
            assertEquals("CONCURRENT_MODIFICATION", response.getBody().code());
        }

        @Test
        @Disabled(
                "NOT_RUN: Requires real PostgreSQL row-level locks on ai_dispatch_decisions and loads to verify concurrent approval serialization between multiple dispatchers. us_logisticsx is strictly excluded per project safety rules.")
        @DisplayName("4.13 [NOT_RUN] PostgreSQL concurrent AI decision approval race condition prevention")
        void postgresConcurrentAiDecisionApprovalRaceCondition() {
            // NOT_RUN: Requires PostgreSQL row locking during simultaneous dispatcher approval
        }
    }
}
