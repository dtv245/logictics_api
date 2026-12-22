package com.company.logicstic.service.driver;

import com.company.logicstic.dto.driverprofile.DriverOperationalStatusView;
import com.company.logicstic.dto.driverprofile.UpdateDriverOperationalStatusRequest;
import com.company.logicstic.entity.DriverOperationalStatus;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverOperationalStatusMapper;
import com.company.logicstic.repository.DriverOperationalStatusRepository;
import com.company.logicstic.repository.TruckRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DriverOperationalStatusService {
    private static final Set<String> AVAILABILITIES =
            Set.of("AVAILABLE", "ON_TRIP", "OFF_DUTY", "ON_LEAVE", "SUSPENDED");

    private final DriverOperationalStatusRepository statuses;
    private final DriverLookup drivers;
    private final TruckRepository trucks;
    private final DriverOperationalStatusMapper mapper;

    public DriverOperationalStatusService(
            DriverOperationalStatusRepository statuses,
            DriverLookup drivers,
            TruckRepository trucks,
            DriverOperationalStatusMapper mapper) {
        this.statuses = statuses;
        this.drivers = drivers;
        this.trucks = trucks;
        this.mapper = mapper;
    }

    public DriverOperationalStatusView get(UUID driverId) {
        drivers.require(driverId);
        DriverOperationalStatus status = statuses.findByEmployee_Id(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver operational status not found: " + driverId));
        return toView(status, driverId);
    }

    @Transactional
    public DriverOperationalStatusView update(UUID driverId, UpdateDriverOperationalStatusRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);

        if (request == null
                || request.availability() == null
                || request.availability().isBlank()) {
            throw new BadRequestException("INVALID_DRIVER_AVAILABILITY", "A driver availability is required");
        }
        String availability = request.availability().trim().toUpperCase(Locale.ROOT);
        if (!AVAILABILITIES.contains(availability)) {
            throw new BadRequestException("INVALID_DRIVER_AVAILABILITY", "Choose a supported driver availability");
        }
        boolean hasLatitude = request.lastKnownLatitude() != null;
        boolean hasLongitude = request.lastKnownLongitude() != null;
        boolean hasTimestamp = request.lastKnownAt() != null;
        if (hasLatitude != hasLongitude || hasLatitude != hasTimestamp) {
            throw new BadRequestException(
                    "INVALID_DRIVER_LOCATION", "Latitude, longitude, and capture time must be supplied together");
        }
        if (request.leaveBalanceDays() != null && request.leaveBalanceDays().signum() < 0) {
            throw new BadRequestException("INVALID_LEAVE_BALANCE", "Leave balance cannot be negative");
        }
        if (request.defaultVehicleId() != null && !trucks.existsById(request.defaultVehicleId())) {
            throw new ResourceNotFoundException("Default vehicle not found: " + request.defaultVehicleId());
        }

        DriverOperationalStatus status = statuses.findByEmployee_Id(driverId).orElseGet(DriverOperationalStatus::new);
        status.setEmployee(driver);
        status.setAvailability(availability);
        status.setDefaultVehicleId(request.defaultVehicleId());
        status.setLastKnownLatitude(request.lastKnownLatitude());
        status.setLastKnownLongitude(request.lastKnownLongitude());
        status.setLastKnownAt(request.lastKnownAt());
        status.setLeaveBalanceDays(request.leaveBalanceDays());
        DriverOperationalStatus saved = statuses.saveAndFlush(status);
        return toView(saved, driverId);
    }

    private DriverOperationalStatusView toView(DriverOperationalStatus status, UUID driverId) {
        var currentTrips = statuses.findCurrentTripIds(driverId, OffsetDateTime.now(ZoneOffset.UTC));
        UUID currentTripId = currentTrips.size() == 1 ? currentTrips.getFirst() : null;
        return mapper.toView(status, currentTripId);
    }
}
