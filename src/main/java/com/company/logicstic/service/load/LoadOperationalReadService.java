package com.company.logicstic.service.load;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.load.LoadOperationalRiskView;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadException;
import com.company.logicstic.mapper.LoadMapper;
import com.company.logicstic.repository.LoadOperationalReadRepository;
import com.company.logicstic.repository.OpenLoadExceptionReadRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class LoadOperationalReadService {

    private static final Sort RISK_SORT = Sort.by(
            Sort.Order.asc("requestedPickupDate").nullsLast(),
            Sort.Order.asc("requestedDeliveryDate").nullsLast(),
            Sort.Order.asc("number"));
    private static final Sort UNASSIGNED_SORT =
            Sort.by(Sort.Order.asc("requestedDeliveryDate").nullsLast(), Sort.Order.asc("number"));

    private final LoadOperationalReadRepository loads;
    private final OpenLoadExceptionReadRepository exceptions;
    private final LoadMapper mapper;

    public LoadOperationalReadService(
            LoadOperationalReadRepository loads, OpenLoadExceptionReadRepository exceptions, LoadMapper mapper) {
        this.loads = loads;
        this.exceptions = exceptions;
        this.mapper = mapper;
    }

    public PagedResponse<LoadOperationalRiskView> findAtRisk(int page, int pageSize) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        PageRequest pageable = PaginationValidator.lookupPageRequest(page, pageSize, RISK_SORT);
        var result = loads.findAtRisk(now, pageable);
        List<UUID> loadIds = result.getContent().stream().map(Load::getId).toList();
        Map<UUID, List<LoadException>> openByLoad = loadIds.isEmpty()
                ? Map.of()
                : exceptions.findOpenByLoadIds(loadIds).stream()
                        .collect(Collectors.groupingBy(
                                exception -> exception.getLoad().getId()));

        return PagedResponse.from(
                result.map(load -> toRiskView(load, openByLoad.getOrDefault(load.getId(), List.of()), now)));
    }

    public PagedResponse<LoadView> findUnassigned(int page, int pageSize) {
        PageRequest pageable = PaginationValidator.lookupPageRequest(page, pageSize, UNASSIGNED_SORT);
        return PagedResponse.from(loads.findUnassigned(pageable).map(mapper::toView));
    }

    private LoadOperationalRiskView toRiskView(Load load, List<LoadException> openExceptions, OffsetDateTime now) {
        List<LoadOperationalRiskView.RiskReason> reasons = new ArrayList<>();
        for (LoadException exception : openExceptions) {
            reasons.add(new LoadOperationalRiskView.RiskReason(
                    "OPEN_EXCEPTION",
                    "An unresolved load exception is recorded",
                    exception.getId(),
                    exception.getType(),
                    exception.getReason(),
                    exception.getOccurredAt(),
                    null));
        }

        if (load.getCancelledAt() == null
                && load.getDeliveredAt() == null
                && load.getPickedUpAt() == null
                && load.getRequestedPickupDate() != null
                && load.getRequestedPickupDate().isBefore(now)) {
            reasons.add(new LoadOperationalRiskView.RiskReason(
                    "PICKUP_OVERDUE",
                    "Pickup deadline passed before pickup was recorded",
                    null,
                    null,
                    null,
                    now,
                    load.getRequestedPickupDate()));
        }
        if (load.getCancelledAt() == null
                && load.getDeliveredAt() == null
                && load.getRequestedDeliveryDate() != null
                && load.getRequestedDeliveryDate().isBefore(now)) {
            reasons.add(new LoadOperationalRiskView.RiskReason(
                    "DELIVERY_OVERDUE",
                    "Delivery deadline passed before delivery was recorded",
                    null,
                    null,
                    null,
                    now,
                    load.getRequestedDeliveryDate()));
        }

        return new LoadOperationalRiskView(mapper.toView(load), load.getAssignedTruck() == null, reasons);
    }
}
