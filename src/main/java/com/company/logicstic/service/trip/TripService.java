package com.company.logicstic.service.trip;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.ExpectedVersionGuard;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.trip.CreateTripRequest;
import com.company.logicstic.dto.trip.TripView;
import com.company.logicstic.dto.trip.UpdateTripRequest;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.TripMapper;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.repository.TruckRepository;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TripService {

    private final TripRepository tripRepository;
    private final TruckRepository truckRepository;
    private final TripMapper tripMapper;
    private final TripDriverAssignmentRepository assignmentRepository;
    private final TripStopRepository tripStopRepository;

    public TripService(
            TripRepository tripRepository,
            TruckRepository truckRepository,
            TripMapper tripMapper,
            TripDriverAssignmentRepository assignmentRepository,
            TripStopRepository tripStopRepository) {
        this.tripRepository = tripRepository;
        this.truckRepository = truckRepository;
        this.tripMapper = tripMapper;
        this.assignmentRepository = assignmentRepository;
        this.tripStopRepository = tripStopRepository;
    }

    public PagedResponse<TripView> search(
            String search,
            String status,
            UUID truckId,
            UUID loadId,
            int page,
            int pageSize,
            String orderBy,
            boolean descending) {
        Sort sort = QuerySortPolicy.sort("trips", orderBy, descending);
        var pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(tripRepository
                .search(
                        search,
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.TRIPS_STATUS, status),
                        truckId,
                        loadId,
                        pageable)
                .map(tripMapper::toView));
    }

    public TripView getById(UUID id) {
        return tripRepository
                .findById(id)
                .map(tripMapper::toView)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + id));
    }

    @Transactional
    public TripView create(CreateTripRequest request) {
        Trip trip = tripMapper.toEntity(request);
        trip.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.TRIPS_STATUS, request.status()));
        resolveRelations(trip, request);
        // Flush so the IDENTITY-generated number is read back into the create response.
        return tripMapper.toView(tripRepository.saveAndFlush(trip));
    }

    @Transactional
    public TripView update(UUID id, UpdateTripRequest command) {
        Trip trip =
                tripRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + id));
        ExpectedVersionGuard.require(command == null ? null : command.expectedVersion(), trip.getVersion());
        CreateTripRequest request = command.toCreateRequest();
        tripMapper.updateEntity(request, trip);
        trip.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.TRIPS_STATUS, request.status()));
        resolveRelations(trip, request);
        return tripMapper.toView(tripRepository.saveAndFlush(trip));
    }

    @Transactional
    public void delete(UUID id) {
        if (!tripRepository.existsById(id)) {
            throw new ResourceNotFoundException("Trip not found: " + id);
        }
        if (assignmentRepository.existsByTripId(id)) {
            throw new ConflictException(
                    "TRIP_ASSIGNMENT_HISTORY_PROTECTED",
                    "Trip cannot be deleted because driver assignment history is attached");
        }
        if (tripStopRepository.existsByTripId(id)) {
            throw new ConflictException(
                    "TRIP_STOP_HISTORY_PROTECTED", "Trip cannot be deleted while operational stops are attached");
        }
        tripRepository.deleteById(id);
    }

    private void resolveRelations(Trip trip, CreateTripRequest req) {
        if (req.truckId() != null) {
            trip.setTruck(truckRepository
                    .findById(req.truckId())
                    .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + req.truckId())));
        } else {
            trip.setTruck(null);
        }
    }
}
