package com.company.logicstic.service.load;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.ai.event.LoadChangedInternalEvent;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.mapper.LoadMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.rating.LoadPickupBusinessDateService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class LoadServiceBusinessValidationTest {

    @Mock
    private LoadRepository loadRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private TruckRepository truckRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private LoadMapper loadMapper;

    @Mock
    private LoadPickupBusinessDateService pickupDates;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private LoadService loadService;

    private final LarkProperties lark = new LarkProperties(
            false,
            "",
            "",
            "",
            "https://open.larksuite.com",
            null,
            "https://open.larksuite.com",
            Duration.ofHours(8),
            Duration.ofMinutes(15),
            "acme");

    @BeforeEach
    void setUp() {
        loadService = new LoadService(
                loadRepository,
                customerRepository,
                truckRepository,
                employeeRepository,
                loadMapper,
                pickupDates,
                eventPublisher,
                lark,
                Clock.systemUTC());
    }

    @Test
    @DisplayName("assignTruck fails with 422 LOAD_IMMUTABLE_STATUS when load is DELIVERED")
    void assignTruck_deliveredLoad_throwsLoadImmutableStatus() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("DELIVERED");

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("LOAD_IMMUTABLE_STATUS", ex.getCode());
        assertEquals("DELIVERED", ex.getParams().get("status"));
        verify(loadRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("assignTruck fails with 422 TRUCK_UNAVAILABLE when truck is in MAINTENANCE")
    void assignTruck_truckInMaintenance_throwsTruckUnavailable() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("PENDING");

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("MAINTENANCE");

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("TRUCK_UNAVAILABLE", ex.getCode());
        assertEquals("MAINTENANCE", ex.getParams().get("truckStatus"));
    }

    @Test
    @DisplayName("assignTruck fails with 422 TRUCK_UNAVAILABLE when truck is OUT_OF_SERVICE")
    void assignTruck_truckOutOfService_throwsTruckUnavailable() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("PENDING");

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("OUT_OF_SERVICE");

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("TRUCK_UNAVAILABLE", ex.getCode());
        assertEquals("OUT_OF_SERVICE", ex.getParams().get("truckStatus"));
    }

    @Test
    @DisplayName("assignTruck fails with 422 TRUCK_SCHEDULE_CONFLICT when truck already assigned to active load")
    void assignTruck_truckScheduleConflict_throwsTruckScheduleConflict() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("PENDING");

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));
        when(loadRepository.existsActiveLoadForTruck(truckId, loadId)).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("TRUCK_SCHEDULE_CONFLICT", ex.getCode());
        assertEquals(truckId, ex.getParams().get("truckId"));
    }

    @Test
    @DisplayName("assignTruck fails with 422 TRUCK_CAPACITY_EXCEEDED when cargo weight exceeds truck capacity")
    void assignTruck_weightExceedsCapacity_throwsTruckCapacityExceeded() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("PENDING");
        load.setWeightLbs(45000.0);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");
        truck.setVehicleCapacity(20000);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));
        when(loadRepository.existsActiveLoadForTruck(truckId, loadId)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("TRUCK_CAPACITY_EXCEEDED", ex.getCode());
        assertEquals(new BigDecimal("20411.66"), ex.getParams().get("weightKg"));
        assertEquals(20000, ex.getParams().get("capacityKg"));
    }

    @Test
    @DisplayName("assignTruck fails with 422 TRUCK_HAZMAT_INCOMPATIBLE when cargo is hazmat but truck lacks placarding")
    void assignTruck_hazmatIncompatible_throwsTruckHazmatIncompatible() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("PENDING");
        load.setIsHazmat(true);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");
        truck.setIsHazmatPlacarded(false);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));
        when(loadRepository.existsActiveLoadForTruck(truckId, loadId)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("TRUCK_HAZMAT_INCOMPATIBLE", ex.getCode());
        assertEquals(true, ex.getParams().get("isHazmat"));
    }

    @Test
    @DisplayName("assignTruck successfully assigns truck when all conditions met")
    void assignTruck_success() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("PENDING");
        load.setWeightLbs(30000.0); // 13.6 t on a 20 t truck
        load.setIsHazmat(false);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");
        truck.setVehicleCapacity(20000);
        truck.setIsHazmatPlacarded(false);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truckId)).thenReturn(Optional.of(truck));
        when(loadRepository.existsActiveLoadForTruck(truckId, loadId)).thenReturn(false);
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));

        LoadView mockView = mock(LoadView.class);
        when(loadMapper.toView(any(Load.class))).thenReturn(mockView);

        LoadView result = loadService.assignTruck(loadId, truckId);

        assertNotNull(result);
        assertEquals("ASSIGNED", load.getStatus());
        assertEquals(truck, load.getAssignedTruck());
        verify(loadRepository).saveAndFlush(load);
    }

    @Test
    @DisplayName("update fails with 422 LOAD_IMMUTABLE_STATUS when load is CANCELLED")
    void update_cancelledLoad_throwsLoadImmutableStatus() {
        UUID loadId = UUID.randomUUID();

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("CANCELLED");
        load.setVersion(1L);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));

        UpdateLoadRequest updateReq = mock(UpdateLoadRequest.class);

        ApiException ex = assertThrows(ApiException.class, () -> loadService.update(loadId, updateReq));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("LOAD_IMMUTABLE_STATUS", ex.getCode());
        assertEquals("CANCELLED", ex.getParams().get("status"));
    }

    private static UpdateLoadRequest updateRequest(long expectedVersion, String status, UUID customerId, UUID truckId) {
        CreateLoadRequest request = mock(CreateLoadRequest.class);
        when(request.status()).thenReturn(status);
        when(request.type()).thenReturn("FTL");
        when(request.source()).thenReturn("MANUAL");
        when(request.customerId()).thenReturn(customerId);
        when(request.assignedTruckId()).thenReturn(truckId);
        UpdateLoadRequest command = mock(UpdateLoadRequest.class);
        when(command.expectedVersion()).thenReturn(expectedVersion);
        when(command.toCreateRequest()).thenReturn(request);
        return command;
    }

    private Load assignedLoad(UUID loadId, String status, Truck truck) {
        Load load = new Load();
        load.setId(loadId);
        load.setStatus(status);
        load.setVersion(1L);
        load.setAssignedTruck(truck);
        return load;
    }

    @Test
    @DisplayName("BUG-01: update to DELIVERED keeping the assigned truck succeeds and does not re-validate it")
    void update_keepAssignedTruck_toDelivered_succeeds() {
        UUID loadId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setStatus("IN_USE");
        Load load = assignedLoad(loadId, "IN_TRANSIT", truck);
        UpdateLoadRequest command = updateRequest(1L, "DELIVERED", customerId, truck.getId());

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));
        when(truckRepository.findById(truck.getId())).thenReturn(Optional.of(truck));
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));
        when(loadMapper.toView(any(Load.class))).thenReturn(mock(LoadView.class));

        assertNotNull(loadService.update(loadId, command));

        assertEquals("DELIVERED", load.getStatus());
        assertEquals(truck, load.getAssignedTruck());
        verify(loadRepository, never()).existsActiveLoadForTruck(any(), any());
        verify(truckRepository, never()).findByIdForUpdate(any());
    }

    @Test
    @DisplayName("BUG-01: assigning a different truck while cancelling is still rejected")
    void update_newTruck_toCancelled_isRejected() {
        UUID loadId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Truck current = new Truck();
        current.setId(UUID.randomUUID());
        Truck other = new Truck();
        other.setId(UUID.randomUUID());
        other.setStatus("AVAILABLE");
        Load load = assignedLoad(loadId, "IN_TRANSIT", current);
        UpdateLoadRequest command = updateRequest(1L, "CANCELLED", customerId, other.getId());

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));
        when(truckRepository.findByIdForUpdate(other.getId())).thenReturn(Optional.of(other));

        ApiException ex = assertThrows(ApiException.class, () -> loadService.update(loadId, command));

        assertEquals("LOAD_IMMUTABLE_STATUS", ex.getCode());
        verify(loadRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BUG-07: assignTruck and a truck change lock the truck row instead of a plain read")
    void truckAssignment_locksTruckRow() {
        UUID loadId = UUID.randomUUID();
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setStatus("AVAILABLE");
        Load load = assignedLoad(loadId, "PENDING", null);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findByIdForUpdate(truck.getId())).thenReturn(Optional.of(truck));
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));
        when(loadMapper.toView(any(Load.class))).thenReturn(mock(LoadView.class));

        loadService.assignTruck(loadId, truck.getId());

        var order = inOrder(loadRepository, truckRepository);
        order.verify(loadRepository).findByIdForUpdate(loadId);
        order.verify(truckRepository).findByIdForUpdate(truck.getId());
        verify(truckRepository, never()).findById(any());
    }

    @Test
    @DisplayName("BUG-02: load-changed events use the configured default tenant, not \"default\"")
    void loadChangedEvent_usesConfiguredDefaultTenant() {
        LoadService service = new LoadService(
                loadRepository,
                customerRepository,
                truckRepository,
                employeeRepository,
                loadMapper,
                pickupDates,
                eventPublisher,
                lark,
                Clock.systemUTC());
        UUID loadId = UUID.randomUUID();
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setStatus("AVAILABLE");
        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(assignedLoad(loadId, "PENDING", null)));
        when(truckRepository.findByIdForUpdate(truck.getId())).thenReturn(Optional.of(truck));
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));
        when(loadMapper.toView(any(Load.class))).thenReturn(mock(LoadView.class));

        service.assignTruck(loadId, truck.getId());

        var captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals("acme", ((LoadChangedInternalEvent) captor.getValue()).tenantId());
    }

    @Test
    @DisplayName("assignTruck throws 404 RESOURCE_NOT_FOUND when load not found")
    void assignTruck_loadNotFound_throws404() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> loadService.assignTruck(loadId, truckId));
    }
}
