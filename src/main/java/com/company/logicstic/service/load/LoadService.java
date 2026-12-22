package com.company.logicstic.service.load;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.ExpectedVersionGuard;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.LoadMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TruckRepository;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Transactional(readOnly = true)
@Validated
public class LoadService {

    private final LoadRepository loadRepository;
    private final CustomerRepository customerRepository;
    private final TruckRepository truckRepository;
    private final EmployeeRepository employeeRepository;
    private final LoadMapper loadMapper;
    private final com.company.logicstic.service.rating.LoadPickupBusinessDateService pickupDates;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final com.company.logicstic.integration.lark.config.LarkProperties larkProperties;

    public LoadService(
            LoadRepository loadRepository,
            CustomerRepository customerRepository,
            TruckRepository truckRepository,
            EmployeeRepository employeeRepository,
            LoadMapper loadMapper,
            com.company.logicstic.service.rating.LoadPickupBusinessDateService pickupDates) {
        this(loadRepository, customerRepository, truckRepository, employeeRepository, loadMapper, pickupDates, null);
    }

    public LoadService(
            LoadRepository loadRepository,
            CustomerRepository customerRepository,
            TruckRepository truckRepository,
            EmployeeRepository employeeRepository,
            LoadMapper loadMapper,
            com.company.logicstic.service.rating.LoadPickupBusinessDateService pickupDates,
            org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this(
                loadRepository,
                customerRepository,
                truckRepository,
                employeeRepository,
                loadMapper,
                pickupDates,
                eventPublisher,
                null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LoadService(
            LoadRepository loadRepository,
            CustomerRepository customerRepository,
            TruckRepository truckRepository,
            EmployeeRepository employeeRepository,
            LoadMapper loadMapper,
            com.company.logicstic.service.rating.LoadPickupBusinessDateService pickupDates,
            org.springframework.context.ApplicationEventPublisher eventPublisher,
            com.company.logicstic.integration.lark.config.LarkProperties larkProperties) {
        this.larkProperties = larkProperties;
        this.loadRepository = loadRepository;
        this.customerRepository = customerRepository;
        this.truckRepository = truckRepository;
        this.employeeRepository = employeeRepository;
        this.loadMapper = loadMapper;
        this.pickupDates = pickupDates;
        this.eventPublisher = eventPublisher;
    }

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
        Sort sort = com.company.logicstic.common.QuerySortPolicy.sort("loads", orderBy, descending);
        var pageable = com.company.logicstic.common.PaginationValidator.pageRequest(page, pageSize, sort);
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
        resolveRelations(load, request, null);
        // Flush first so the generated ID and number exist for the pickup-date audit.
        load = loadRepository.saveAndFlush(load);
        pickupDates.capture(load, request.requestedPickupBusinessDate(), request.requestedPickupDateProvenance());
        Load saved = loadRepository.saveAndFlush(load);
        publishLoadChanged(saved.getId(), java.util.Set.of("status", "origin", "destination", "dates", "weight"));
        return loadMapper.toView(saved);
    }

    @Transactional
    public LoadView update(UUID id, @Valid UpdateLoadRequest command) {
        Load load = loadRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + id));
        if (load.getStatus() != null
                && java.util.Set.of("DELIVERED", "CANCELLED", "COMPLETED")
                        .contains(load.getStatus().toUpperCase(java.util.Locale.ROOT))) {
            throw new com.company.logicstic.exception.ApiException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.LOAD_IMMUTABLE_STATUS.code(),
                    "Cannot update load in final status: " + load.getStatus(),
                    java.util.Map.of("status", load.getStatus()));
        }
        ExpectedVersionGuard.require(command == null ? null : command.expectedVersion(), load.getVersion());
        CreateLoadRequest request = command.toCreateRequest();
        LoadRequestValidator.validate(request);
        UUID previousTruckId =
                load.getAssignedTruck() == null ? null : load.getAssignedTruck().getId();
        loadMapper.updateEntity(request, load);
        applyEnums(load, request);
        resolveRelations(load, request, previousTruckId);
        pickupDates.capture(load, request.requestedPickupBusinessDate(), request.requestedPickupDateProvenance());
        Load saved = loadRepository.saveAndFlush(load);
        publishLoadChanged(
                saved.getId(),
                java.util.Set.of("status", "origin", "destination", "dates", "weight", "assignedTruckId"));
        return loadMapper.toView(saved);
    }

    @Transactional
    public LoadView assignTruck(UUID id, UUID truckId) {
        Load load = loadRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + id));
        // Lock order load -> truck, the same as AiDispatchService.approveDecision,
        // so two concurrent assignments of one truck cannot both pass the
        // active-load check and the two paths cannot deadlock each other.
        Truck truck = truckRepository
                .findByIdForUpdate(truckId)
                .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + truckId));
        validateTruckAssignment(load, truck);
        load.setAssignedTruck(truck);
        load.setStatus("ASSIGNED");
        Load saved = loadRepository.saveAndFlush(load);
        publishLoadChanged(saved.getId(), java.util.Set.of("assignedTruckId", "status"));
        return loadMapper.toView(saved);
    }

    private void validateTruckAssignment(Load load, Truck truck) {
        if (load.getStatus() != null
                && java.util.Set.of("DELIVERED", "CANCELLED", "COMPLETED")
                        .contains(load.getStatus().toUpperCase(java.util.Locale.ROOT))) {
            throw new com.company.logicstic.exception.ApiException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.LOAD_IMMUTABLE_STATUS.code(),
                    "Cannot assign truck to a completed or cancelled load",
                    java.util.Map.of("status", load.getStatus()));
        }

        if (truck.getStatus() != null
                && java.util.Set.of("MAINTENANCE", "OUT_OF_SERVICE")
                        .contains(truck.getStatus().toUpperCase(java.util.Locale.ROOT))) {
            throw new com.company.logicstic.exception.ApiException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.TRUCK_UNAVAILABLE.code(),
                    "Truck is not available: " + truck.getStatus(),
                    java.util.Map.of("truckStatus", truck.getStatus()));
        }

        if (loadRepository != null
                && loadRepository.existsActiveLoadForTruck(
                        truck.getId(), load.getId() != null ? load.getId() : UUID.randomUUID())) {
            throw new com.company.logicstic.exception.ApiException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.TRUCK_SCHEDULE_CONFLICT.code(),
                    "Truck is already assigned to another active load",
                    java.util.Map.of("truckId", truck.getId()));
        }

        if (load.getWeightLbs() != null
                && truck.getVehicleCapacity() != null
                && load.getWeightLbs() > truck.getVehicleCapacity()) {
            throw new com.company.logicstic.exception.ApiException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.TRUCK_CAPACITY_EXCEEDED.code(),
                    "Load weight (" + load.getWeightLbs() + " lbs) exceeds truck capacity ("
                            + truck.getVehicleCapacity() + " lbs)",
                    java.util.Map.of("weightLbs", load.getWeightLbs(), "capacity", truck.getVehicleCapacity()));
        }

        if (Boolean.TRUE.equals(load.getIsHazmat()) && !Boolean.TRUE.equals(truck.getIsHazmatPlacarded())) {
            throw new com.company.logicstic.exception.ApiException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.TRUCK_HAZMAT_INCOMPATIBLE.code(),
                    "Hazmat cargo requires a hazmat placarded truck",
                    java.util.Map.of("isHazmat", load.getIsHazmat()));
        }
    }

    private void publishLoadChanged(UUID loadId, java.util.Set<String> fields) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.company.logicstic.ai.event.LoadChangedInternalEvent(
                    loadId,
                    // Same resolution as the AI controllers, so generated gaps land in the
                    // tenant the UI and runDispatch read (previously fell back to "default").
                    larkProperties != null
                            ? larkProperties.currentTenantOrDefault()
                            : com.company.logicstic.tenancy.TenantContext.getTenantId()
                                    .orElse(
                                            com.company.logicstic.integration.lark.config.LarkProperties
                                                    .DEFAULT_TENANT_ID),
                    "TMS",
                    fields,
                    java.time.Instant.now()));
        }
    }

    @Transactional
    public void delete(UUID id) {
        loadRepository
                .findByIdForUpdate(id)
                .filter(l -> l.getPickupBusinessDateChangeId() != null)
                .ifPresent(l -> {
                    throw new com.company.logicstic.exception.ApiException(
                            org.springframework.http.HttpStatus.CONFLICT,
                            "LOAD_PICKUP_DATE_HISTORY_PROTECTED",
                            "Audited pickup-date history must be preserved");
                });
        if (!loadRepository.existsById(id)) {
            throw new ResourceNotFoundException("Load not found: " + id);
        }
        loadRepository.deleteById(id);
    }

    /**
     * @param previousTruckId the truck assigned before this request, or null for a new load.
     *        Keeping the same truck is not a new assignment, so it is not re-validated:
     *        otherwise moving an assigned load to DELIVERED/COMPLETED/CANCELLED would be
     *        rejected as "assigning a truck to a finished load".
     */
    private void resolveRelations(Load load, CreateLoadRequest req, UUID previousTruckId) {
        load.setCustomer(customerRepository
                .findById(req.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + req.customerId())));

        if (req.assignedTruckId() != null) {
            boolean newAssignment = !req.assignedTruckId().equals(previousTruckId);
            Truck truck = (newAssignment
                            ? truckRepository.findByIdForUpdate(req.assignedTruckId())
                            : truckRepository.findById(req.assignedTruckId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + req.assignedTruckId()));
            if (newAssignment) {
                validateTruckAssignment(load, truck);
            }
            load.setAssignedTruck(truck);
        } else {
            load.setAssignedTruck(null);
        }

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
