package com.company.logicstic.service.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.cost.CreateShipmentCostRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.ShipmentCostRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.calculation.ApprovedExpenseProjector;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShipmentCostSourceIdempotencyTest {

    @Mock
    ShipmentCostRepository costs;

    @Mock
    LoadRepository loads;

    @Mock
    TripRepository trips;

    @Mock
    TripStopRepository stops;

    @Mock
    TruckRepository trucks;

    @Mock
    ExpenseRepository expenses;

    @Mock
    EmployeeRepository employees;

    @Mock
    ApprovedExpenseProjector projector;

    private ShipmentCostEngine engine;
    private Load load;
    private UUID sourceId;

    @BeforeEach
    void setup() {
        engine = new ShipmentCostEngine(
                costs, loads, trips, stops, trucks, expenses, employees, projector, Clock.systemUTC());
        load = new Load();
        load.setId(UUID.randomUUID());
        sourceId = UUID.randomUUID();
        when(loads.findById(load.getId())).thenReturn(Optional.of(load));
    }

    @Test
    void retriesWithTheSameSourceAndPayloadReturnTheExistingCost() {
        ShipmentCost existing = existingCost();
        when(costs.findBySourceTypeAndSourceId("MANUAL", sourceId)).thenReturn(Optional.of(existing));

        var result = engine.createCost(load.getId(), request(new BigDecimal("10.0000")));

        assertEquals(existing.getId(), result.id());
        assertEquals("VOIDED", result.status());
        verify(costs, never()).save(ArgumentMatchers.any());
    }

    @Test
    void reusingTheSameSourceForDifferentMoneyReturnsAConflict() {
        when(costs.findBySourceTypeAndSourceId("MANUAL", sourceId)).thenReturn(Optional.of(existingCost()));

        ConflictException error = assertThrows(
                ConflictException.class, () -> engine.createCost(load.getId(), request(new BigDecimal("12.00"))));

        assertEquals("SHIPMENT_COST_SOURCE_CONFLICT", error.getCode());
        verify(costs, never()).save(ArgumentMatchers.any());
    }

    private ShipmentCost existingCost() {
        ShipmentCost cost = new ShipmentCost();
        cost.setId(UUID.randomUUID());
        cost.setLoad(load);
        cost.setCategory("OTHER");
        cost.setCostBasis("ACTUAL");
        cost.setStatus("VOIDED");
        cost.setSourceType("MANUAL");
        cost.setSourceId(sourceId);
        cost.setAmount(new BigDecimal("10.00"));
        cost.setCurrency("USD");
        cost.setAllocationMethod("DIRECT");
        return cost;
    }

    private CreateShipmentCostRequest request(BigDecimal amount) {
        return new CreateShipmentCostRequest(
                null, null, null, "OTHER", "ACTUAL", null, "MANUAL", sourceId, "DIRECT", null, null, null, amount,
                "USD", null, null);
    }
}
