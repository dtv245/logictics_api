package com.company.logicstic.service;

import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.LoadMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.rating.LoadPickupBusinessDateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoadServiceBusinessValidationTest {

    @Mock private LoadRepository loadRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private TruckRepository truckRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private LoadMapper loadMapper;
    @Mock private LoadPickupBusinessDateService pickupDates;
    @Mock private ApplicationEventPublisher eventPublisher;

    private LoadService loadService;

    @BeforeEach
    void setUp() {
        loadService = new LoadService(
                loadRepository, customerRepository, truckRepository, employeeRepository,
                loadMapper, pickupDates, eventPublisher
        );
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
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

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
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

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
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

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
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));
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
        truck.setVehicleCapacity(40000);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));
        when(loadRepository.existsActiveLoadForTruck(truckId, loadId)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class, () -> loadService.assignTruck(loadId, truckId));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("TRUCK_CAPACITY_EXCEEDED", ex.getCode());
        assertEquals(45000.0, ex.getParams().get("weightLbs"));
        assertEquals(40000, ex.getParams().get("capacity"));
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
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));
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
        load.setWeightLbs(30000.0);
        load.setIsHazmat(false);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");
        truck.setVehicleCapacity(40000);
        truck.setIsHazmatPlacarded(false);

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));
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

    @Test
    @DisplayName("assignTruck throws 404 RESOURCE_NOT_FOUND when load not found")
    void assignTruck_loadNotFound_throws404() {
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();

        when(loadRepository.findByIdForUpdate(loadId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> loadService.assignTruck(loadId, truckId));
    }
}
