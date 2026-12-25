package com.company.logicstic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.mapper.CustomerMapper;
import com.company.logicstic.mapper.TripMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.customer.CustomerService;
import com.company.logicstic.service.trip.TripService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProtectedParentDeleteTest {

    @Mock
    CustomerRepository customers;

    @Mock
    CustomerMapper customerMapper;

    @Mock
    LoadRepository loads;

    @Mock
    InvoiceRepository invoices;

    @Mock
    TripRepository trips;

    @Mock
    TruckRepository trucks;

    @Mock
    TripMapper tripMapper;

    @Mock
    TripDriverAssignmentRepository assignments;

    @Mock
    TripStopRepository stops;

    @Test
    void customerDeleteExplainsWhenLoadsOrInvoicesPreserveTheCustomer() {
        UUID id = UUID.randomUUID();
        when(customers.existsById(id)).thenReturn(true);
        when(loads.existsByCustomerId(id)).thenReturn(true);

        var service = new CustomerService(customers, customerMapper, loads, invoices);
        ConflictException error = assertThrows(ConflictException.class, () -> service.delete(id));

        assertEquals("CUSTOMER_HAS_BUSINESS_HISTORY", error.getCode());
        verify(customers, never()).deleteById(id);
    }

    @Test
    void tripDeleteExplainsThatAssignmentHistoryIsImmutable() {
        UUID id = UUID.randomUUID();
        when(trips.existsById(id)).thenReturn(true);
        when(assignments.existsByTripId(id)).thenReturn(true);

        var service = new TripService(trips, trucks, tripMapper, assignments, stops, null);
        ConflictException error = assertThrows(ConflictException.class, () -> service.delete(id));

        assertEquals("TRIP_ASSIGNMENT_HISTORY_PROTECTED", error.getCode());
        verify(trips, never()).deleteById(id);
    }

    @Test
    void tripDeleteExplainsWhenOperationalStopsRemain() {
        UUID id = UUID.randomUUID();
        when(trips.existsById(id)).thenReturn(true);
        when(assignments.existsByTripId(id)).thenReturn(false);
        when(stops.existsByTripId(id)).thenReturn(true);

        var service = new TripService(trips, trucks, tripMapper, assignments, stops, null);
        ConflictException error = assertThrows(ConflictException.class, () -> service.delete(id));

        assertEquals("TRIP_STOP_HISTORY_PROTECTED", error.getCode());
        verify(trips, never()).deleteById(id);
    }
}
