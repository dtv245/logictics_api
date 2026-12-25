package com.company.logicstic.service.load;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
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
import com.company.logicstic.service.rating.LoadPickupBusinessDateService;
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
                employeeRepository,
                loadMapper,
                pickupDates,
                eventPublisher,
                lark,
                Clock.systemUTC());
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
    @DisplayName("BUG-01: update to DELIVERED with the truck the form read succeeds")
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
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));
        when(loadMapper.toView(any(Load.class))).thenReturn(mock(LoadView.class));

        assertNotNull(loadService.update(loadId, command));

        assertEquals("DELIVERED", load.getStatus());
        assertEquals(truck, load.getAssignedTruck());
    }

    @Test
    @DisplayName("BR-LOAD-02: leaving the truck out keeps the truck of the trip")
    void update_withoutTruck_keepsTheTruckOfTheTrip() {
        UUID customerId = UUID.randomUUID();
        Truck truck = truck();
        Load load = assignedLoad(UUID.randomUUID(), "ASSIGNED", truck);
        UpdateLoadRequest command = updateRequest(1L, "ASSIGNED", customerId, null);
        when(loadRepository.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));

        loadService.update(load.getId(), command);

        assertEquals(truck, load.getAssignedTruck());
    }

    @Test
    @DisplayName("BR-LOAD-02: a truck cannot be chosen on the load itself")
    void aTruckOnTheLoadItself_isRefused() {
        Load load = assignedLoad(UUID.randomUUID(), "ASSIGNED", truck());
        UUID other = UUID.randomUUID();
        CreateLoadRequest request = mock(CreateLoadRequest.class);
        when(request.assignedTruckId()).thenReturn(other);
        UpdateLoadRequest command = mock(UpdateLoadRequest.class);
        when(command.expectedVersion()).thenReturn(1L);
        when(command.toCreateRequest()).thenReturn(request);
        when(loadRepository.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));

        ApiException onUpdate = assertThrows(ApiException.class, () -> loadService.update(load.getId(), command));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, onUpdate.getStatus());
        assertEquals("LOAD_TRUCK_SET_BY_TRIP", onUpdate.getCode());
        assertEquals(other, onUpdate.getParams().get("truckId"));

        when(request.status()).thenReturn("DRAFT");
        when(request.type()).thenReturn("FTL");
        when(request.source()).thenReturn("MANUAL");
        when(loadMapper.toEntity(request)).thenReturn(new Load());
        ApiException onCreate = assertThrows(ApiException.class, () -> loadService.create(request));
        assertEquals("LOAD_TRUCK_SET_BY_TRIP", onCreate.getCode());
        verify(loadRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("BUG-02: load-changed events use the configured default tenant, not \"default\"")
    void loadChangedEvent_usesConfiguredDefaultTenant() {
        UUID customerId = UUID.randomUUID();
        Load load = assignedLoad(UUID.randomUUID(), "PENDING", null);
        UpdateLoadRequest command = updateRequest(1L, "PENDING", customerId, null);
        when(loadRepository.findByIdForUpdate(load.getId())).thenReturn(Optional.of(load));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(new Customer()));
        when(loadRepository.saveAndFlush(any(Load.class))).thenAnswer(i -> i.getArgument(0));

        loadService.update(load.getId(), command);

        var captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals("acme", ((LoadChangedInternalEvent) captor.getValue()).tenantId());
    }

    @Test
    @DisplayName("update throws 404 RESOURCE_NOT_FOUND when load not found")
    void update_loadNotFound_throws404() {
        UUID loadId = UUID.randomUUID();
        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> loadService.update(loadId, mock(UpdateLoadRequest.class)));
    }

    private static Truck truck() {
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        return truck;
    }
}
