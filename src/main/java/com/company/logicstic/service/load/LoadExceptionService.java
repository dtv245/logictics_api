package com.company.logicstic.service.load;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.PersonNames;
import com.company.logicstic.dto.CurrentUserResponse;
import com.company.logicstic.dto.load.CreateLoadExceptionRequest;
import com.company.logicstic.dto.load.LoadExceptionView;
import com.company.logicstic.dto.load.ResolveLoadExceptionRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadException;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadExceptionRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.service.system.CurrentUserService;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Incidents on a load (delay, damage, breakdown, ...): report, list and resolve. */
@Service
@Transactional(readOnly = true)
public class LoadExceptionService {

    /** Device clocks drift; an occurredAt this far ahead of the server is still accepted. */
    static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private final LoadExceptionRepository exceptions;
    private final LoadRepository loads;
    private final EmployeeRepository employees;
    private final CurrentUserService currentUser;
    private final Clock clock;

    @Autowired
    public LoadExceptionService(
            LoadExceptionRepository exceptions,
            LoadRepository loads,
            EmployeeRepository employees,
            CurrentUserService currentUser) {
        this(exceptions, loads, employees, currentUser, Clock.systemUTC());
    }

    LoadExceptionService(
            LoadExceptionRepository exceptions,
            LoadRepository loads,
            EmployeeRepository employees,
            CurrentUserService currentUser,
            Clock clock) {
        this.exceptions = exceptions;
        this.loads = loads;
        this.employees = employees;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** @param status OPEN, RESOLVED or null for all; newest first */
    public List<LoadExceptionView> list(UUID loadId, String status) {
        requireLoad(loadId);
        String filter =
                status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        if (filter != null && !filter.equals("OPEN") && !filter.equals("RESOLVED")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "ENUM_VALUE_INVALID",
                    "status must be one of [OPEN, RESOLVED]",
                    Map.of("field", "status", "allowed", List.of("OPEN", "RESOLVED")));
        }
        return exceptions.findByLoadIdOrderByOccurredAtDescIdAsc(loadId).stream()
                .filter(e -> filter == null || (e.getResolvedAt() != null) == filter.equals("RESOLVED"))
                .map(LoadExceptionView::of)
                .toList();
    }

    @Transactional
    public LoadExceptionView report(UUID loadId, CreateLoadExceptionRequest request) {
        Load load = requireLoad(loadId);
        String type = ApiEnumVocabulary.require(ApiEnumVocabulary.LOAD_EXCEPTIONS_TYPE, request.type());
        OffsetDateTime now = now();
        OffsetDateTime occurredAt = request.occurredAt() == null ? now : request.occurredAt();
        if (occurredAt.isAfter(now.plus(CLOCK_SKEW))) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "EXCEPTION_OCCURRED_IN_FUTURE",
                    "occurredAt cannot be in the future",
                    Map.of("field", "occurredAt"));
        }
        CurrentUserResponse reporter = currentUser.requireMappedEmployee();
        String reporterName = employees
                .findById(reporter.employeeId())
                .map(e -> PersonNames.fullName(e.getFirstName(), e.getLastName()))
                .filter(name -> name != null && !name.isBlank())
                .orElse(reporter.email() != null ? reporter.email() : reporter.subject());

        LoadException exception = new LoadException();
        exception.setLoad(load);
        exception.setType(type);
        exception.setReason(request.reason().trim());
        exception.setOccurredAt(occurredAt);
        exception.setReportedById(reporter.employeeId());
        exception.setReportedByName(truncate(reporterName, 200));
        return LoadExceptionView.of(exceptions.saveAndFlush(exception));
    }

    @Transactional
    public LoadExceptionView resolve(UUID loadId, UUID exceptionId, ResolveLoadExceptionRequest request) {
        LoadException exception = exceptions
                .findById(exceptionId)
                .filter(e -> e.getLoad() != null && loadId.equals(e.getLoad().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Load exception not found: " + exceptionId));
        if (exception.getResolvedAt() != null) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "EXCEPTION_ALREADY_RESOLVED",
                    "The exception is already resolved",
                    Map.of("resolvedAt", exception.getResolvedAt()));
        }
        OffsetDateTime now = now();
        exception.setResolvedAt(
                exception.getOccurredAt() != null && exception.getOccurredAt().isAfter(now)
                        ? exception.getOccurredAt()
                        : now);
        exception.setResolution(request.resolution().trim());
        return LoadExceptionView.of(exceptions.saveAndFlush(exception));
    }

    private Load requireLoad(UUID loadId) {
        return loads.findById(loadId).orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
