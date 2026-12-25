package com.company.logicstic.service.load;

import com.company.logicstic.ai.event.LoadChangedInternalEvent;
import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.ExpectedVersionGuard;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ErrorCode;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.mapper.LoadMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.service.rating.LoadPickupBusinessDateService;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Transactional(readOnly = true)
@Validated
@RequiredArgsConstructor
public class LoadService {

    private final LoadRepository loadRepository;
    private final CustomerRepository customerRepository;
    private final EmployeeRepository employeeRepository;
    private final LoadMapper loadMapper;
    private final LoadPickupBusinessDateService pickupDates;
    private final ApplicationEventPublisher eventPublisher;
    private final LarkProperties larkProperties;
    private final Clock clock;

    public PagedResponse<LoadView> search(
            String search,
            String status,
            UUID customerId,
            UUID truckId,
            UUID dispatcherId,
            int page,
            int pageSize,
            String orderBy,
            boolean descending) {
        Sort sort = QuerySortPolicy.sort("loads", orderBy, descending);
        var pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(loadRepository
                .search(
                        search,
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.LOADS_STATUS, status),
                        customerId,
                        truckId,
                        dispatcherId,
                        pageable)
                .map(loadMapper::toView));
    }

    /** Stores the canonical UPPER_SNAKE values; rejects values outside the published vocabulary. */
    private static void applyEnums(Load load, CreateLoadRequest request) {
        load.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.LOADS_STATUS, request.status()));
        load.setType(ApiEnumVocabulary.require(ApiEnumVocabulary.LOADS_TYPE, request.type()));
        load.setSource(ApiEnumVocabulary.require(ApiEnumVocabulary.LOADS_SOURCE, request.source()));
    }

    public LoadView getById(UUID id) {
        return loadRepository
                .findById(id)
                .map(loadMapper::toView)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + id));
    }

    @Transactional
    public LoadView create(@Valid CreateLoadRequest request) {
        LoadRequestValidator.validate(request);
        Load load = loadMapper.toEntity(request);
        applyEnums(load, request);
        requireTruckOfTrip(load, request);
        resolveRelations(load, request);
        // Flush first so the generated ID and number exist for the pickup-date audit.
        load = loadRepository.saveAndFlush(load);
        pickupDates.capture(load, request.requestedPickupBusinessDate(), request.requestedPickupDateProvenance());
        Load saved = loadRepository.saveAndFlush(load);
        publishLoadChanged(saved.getId(), Set.of("status", "origin", "destination", "dates", "weight"));
        return loadMapper.toView(saved);
    }

    @Transactional
    public LoadView update(UUID id, @Valid UpdateLoadRequest command) {
        Load load = loadRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + id));
        if (load.getStatus() != null
                && Set.of("DELIVERED", "CANCELLED", "COMPLETED")
                        .contains(load.getStatus().toUpperCase(Locale.ROOT))) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCode.LOAD_IMMUTABLE_STATUS.code(),
                    "Cannot update load in final status: " + load.getStatus(),
                    Map.of("status", load.getStatus()));
        }
        ExpectedVersionGuard.require(command == null ? null : command.expectedVersion(), load.getVersion());
        CreateLoadRequest request = command.toCreateRequest();
        LoadRequestValidator.validate(request);
        requireTruckOfTrip(load, request);
        loadMapper.updateEntity(request, load);
        applyEnums(load, request);
        resolveRelations(load, request);
        pickupDates.capture(load, request.requestedPickupBusinessDate(), request.requestedPickupDateProvenance());
        Load saved = loadRepository.saveAndFlush(load);
        publishLoadChanged(saved.getId(), Set.of("status", "origin", "destination", "dates", "weight"));
        return loadMapper.toView(saved);
    }

    /**
     * A load gets its truck from its trip (BR-LOAD-02). A form may send back the truck it read, or leave
     * it out; asking for another one is refused instead of being ignored.
     */
    private static void requireTruckOfTrip(Load load, CreateLoadRequest request) {
        UUID requested = request.assignedTruckId();
        UUID current =
                load.getAssignedTruck() == null ? null : load.getAssignedTruck().getId();
        if (requested != null && !requested.equals(current)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCode.LOAD_TRUCK_SET_BY_TRIP.code(),
                    "A load gets its truck from its trip: put the load on a trip of that truck",
                    Map.of("truckId", requested));
        }
    }

    private void publishLoadChanged(UUID loadId, Set<String> fields) {
        eventPublisher.publishEvent(new LoadChangedInternalEvent(
                loadId,
                // Same resolution as the AI controllers, so generated gaps land in the
                // tenant the UI and runDispatch read (previously fell back to "default").
                larkProperties.currentTenantOrDefault(),
                "TMS",
                fields,
                Instant.now(clock)));
    }

    @Transactional
    public void delete(UUID id) {
        loadRepository
                .findByIdForUpdate(id)
                .filter(l -> l.getPickupBusinessDateChangeId() != null)
                .ifPresent(l -> {
                    throw new ApiException(
                            HttpStatus.CONFLICT,
                            "LOAD_PICKUP_DATE_HISTORY_PROTECTED",
                            "Audited pickup-date history must be preserved");
                });
        if (!loadRepository.existsById(id)) {
            throw new ResourceNotFoundException("Load not found: " + id);
        }
        loadRepository.deleteById(id);
    }

    private void resolveRelations(Load load, CreateLoadRequest req) {
        load.setCustomer(customerRepository
                .findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + req.customerId())));

        if (req.assignedDispatcherId() != null) {
            load.setAssignedDispatcher(employeeRepository
                    .findById(req.assignedDispatcherId())
                    .orElseThrow(
                            () -> new ResourceNotFoundException("Employee not found: " + req.assignedDispatcherId())));
        } else {
            load.setAssignedDispatcher(null);
        }
    }
}
