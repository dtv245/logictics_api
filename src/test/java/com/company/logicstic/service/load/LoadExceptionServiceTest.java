package com.company.logicstic.service.load;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.CurrentUserResponse;
import com.company.logicstic.dto.load.CreateLoadExceptionRequest;
import com.company.logicstic.dto.load.ResolveLoadExceptionRequest;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadException;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadExceptionRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.service.system.CurrentUserService;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoadExceptionServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T08:00:00Z");

    private final LoadExceptionRepository exceptions = mock(LoadExceptionRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final LoadExceptionService service = new LoadExceptionService(
            exceptions, loads, employees, currentUser, Clock.fixed(Instant.from(NOW), ZoneOffset.UTC));
    private final UUID reporterId = UUID.randomUUID();
    private Load load;

    @BeforeEach
    void setUp() {
        load = new Load();
        load.setId(UUID.randomUUID());
        when(loads.findById(load.getId())).thenReturn(Optional.of(load));
        when(currentUser.requireMappedEmployee())
                .thenReturn(new CurrentUserResponse("sub", "lan@x.test", "t1", List.of("DISPATCHER"), reporterId));
        Employee reporter = new Employee();
        reporter.setFirstName("Lan");
        reporter.setLastName("Nguyen");
        when(employees.findById(reporterId)).thenReturn(Optional.of(reporter));
        when(exceptions.saveAndFlush(any())).thenAnswer(call -> {
            LoadException e = call.getArgument(0);
            if (e.getId() == null) e.setId(UUID.randomUUID());
            return e;
        });
    }

    @Test
    void reportCanonicalisesTheTypeAndRecordsTheReporter() {
        var view = service.report(load.getId(), new CreateLoadExceptionRequest("delay", "  Traffic jam  ", null));

        assertEquals("DELAY", view.type());
        assertEquals("Traffic jam", view.reason());
        assertEquals(NOW, view.occurredAt());
        assertEquals(reporterId, view.reportedById());
        assertEquals("Lan Nguyen", view.reportedByName());
        assertFalse(view.resolved());
    }

    @Test
    void reportRejectsAnUnknownTypeAndAFutureTime() {
        ApiException type = assertThrows(
                ApiException.class,
                () -> service.report(load.getId(), new CreateLoadExceptionRequest("alien", "x", null)));
        assertEquals("ENUM_VALUE_INVALID", type.getCode());

        assertEquals(
                "EXCEPTION_OCCURRED_IN_FUTURE",
                assertThrows(
                                ApiException.class,
                                () -> service.report(
                                        load.getId(), new CreateLoadExceptionRequest("DELAY", "x", NOW.plusMinutes(6))))
                        .getCode());
        assertDoesNotThrow(
                () -> service.report(load.getId(), new CreateLoadExceptionRequest("DELAY", "x", NOW.plusMinutes(4))));

        UUID missing = UUID.randomUUID();
        assertThrows(
                ResourceNotFoundException.class,
                () -> service.report(missing, new CreateLoadExceptionRequest("DELAY", "x", null)));
    }

    @Test
    void resolveOnceOnlyAndOnlyThroughItsOwnLoad() {
        LoadException open = new LoadException();
        open.setId(UUID.randomUUID());
        open.setLoad(load);
        open.setType("DAMAGE");
        open.setOccurredAt(NOW.minusHours(1));
        when(exceptions.findById(open.getId())).thenReturn(Optional.of(open));

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.resolve(UUID.randomUUID(), open.getId(), new ResolveLoadExceptionRequest("done")));

        var resolved = service.resolve(load.getId(), open.getId(), new ResolveLoadExceptionRequest(" Claim filed "));
        assertTrue(resolved.resolved());
        assertEquals(NOW, resolved.resolvedAt());
        assertEquals("Claim filed", resolved.resolution());

        assertEquals(
                "EXCEPTION_ALREADY_RESOLVED",
                assertThrows(
                                ApiException.class,
                                () -> service.resolve(
                                        load.getId(), open.getId(), new ResolveLoadExceptionRequest("again")))
                        .getCode());
    }

    @Test
    void listFiltersByOpenOrResolved() {
        LoadException open = new LoadException();
        open.setId(UUID.randomUUID());
        open.setLoad(load);
        LoadException closed = new LoadException();
        closed.setId(UUID.randomUUID());
        closed.setLoad(load);
        closed.setResolvedAt(NOW);
        when(exceptions.findByLoadIdOrderByOccurredAtDescIdAsc(load.getId())).thenReturn(List.of(open, closed));

        assertEquals(2, service.list(load.getId(), null).size());
        assertEquals(
                List.of(open.getId()),
                service.list(load.getId(), "open").stream().map(v -> v.id()).toList());
        assertEquals(
                List.of(closed.getId()),
                service.list(load.getId(), "RESOLVED").stream().map(v -> v.id()).toList());
        assertEquals(
                "ENUM_VALUE_INVALID",
                assertThrows(ApiException.class, () -> service.list(load.getId(), "x"))
                        .getCode());
    }
}
