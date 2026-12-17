package com.company.logicstic.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import com.company.logicstic.dto.load.LoadEventView;
import com.company.logicstic.dto.load.LoadTimelineResponse;
import com.company.logicstic.dto.load.RecordLoadEventRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadEvent;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.LoadEventRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
public class LoadTimelineService {

    private final LoadRepository loadRepository;
    private final LoadEventRepository loadEventRepository;
    private final TripRepository tripRepository;
    private final TripStopRepository tripStopRepository;

    @Transactional
    public LoadEventView recordEvent(UUID loadId, RecordLoadEventRequest req) {
        validateRecordEventRequest(req);
        Load load = loadRepository.findById(loadId)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));

        LoadEvent event = new LoadEvent();
        event.setLoad(load);
        event.setEventType(req.eventType());
        event.setPreviousStatus(req.previousStatus() != null ? req.previousStatus() : load.getStatus());
        event.setNewStatus(req.newStatus());
        event.setOccurredAt(req.occurredAt() != null ? req.occurredAt() : OffsetDateTime.now());
        event.setLatitude(req.latitude());
        event.setLongitude(req.longitude());
        event.setSource(req.source() != null && !req.source().isBlank() ? req.source() : "SYSTEM");
        event.setActorId(req.actorId());
        event.setDocumentId(req.documentId());
        event.setNote(req.note());

        if (req.tripId() != null) {
            Trip trip = tripRepository.findById(req.tripId()).orElse(null);
            event.setTrip(trip);
        }

        if (req.tripStopId() != null) {
            TripStop stop = tripStopRepository.findById(req.tripStopId()).orElse(null);
            event.setTripStop(stop);
        }

        // If event specifies newStatus, transition load status
        if (req.newStatus() != null && !req.newStatus().isBlank()) {
            load.setStatus(req.newStatus());
            loadRepository.save(load);
        }

        LoadEvent saved = loadEventRepository.save(event);
        return toEventView(saved);
    }

    private static void validateRecordEventRequest(RecordLoadEventRequest request) {
        if (request == null || request.eventType() == null || request.eventType().isBlank()) {
            throw new BadRequestException("LOAD_EVENT_INPUT_REQUIRED", "eventType is required");
        }
        requireMaxLength("eventType", request.eventType(), 60);
        requireMaxLength("previousStatus", request.previousStatus(), 40);
        requireMaxLength("newStatus", request.newStatus(), 40);
        requireMaxLength("source", request.source(), 30);
        requireMaxLength("note", request.note(), 2000);
    }

    private static void requireMaxLength(String field, String value, int maximum) {
        if (value != null && value.length() > maximum) {
            throw new BadRequestException("LOAD_EVENT_FIELD_TOO_LONG", field + " must be at most " + maximum + " characters");
        }
    }

    @Transactional(readOnly = true)
    public LoadTimelineResponse getTimeline(UUID loadId, Pageable pageable) {
        Load load = loadRepository.findById(loadId)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));

        Page<LoadEventView> events = loadEventRepository.findPageByLoadId(loadId, pageable).map(this::toEventView);

        return new LoadTimelineResponse(
                load.getId(),
                load.getNumber() != null ? String.valueOf(load.getNumber()) : null,
                load.getStatus(),
                events.getContent(),
                com.company.logicstic.dto.PageInfo.ofOneBased(events)
        );
    }

    @Transactional(readOnly = true)
    public LoadTimelineResponse getTimeline(UUID loadId) {
        Pageable firstPage = org.springframework.data.domain.PageRequest.of(0, 100,
                org.springframework.data.domain.Sort.by("occurredAt").descending().and(org.springframework.data.domain.Sort.by("id")));
        return getTimeline(loadId, firstPage);
    }

    private LoadEventView toEventView(LoadEvent e) {
        return new LoadEventView(
                e.getId(),
                e.getLoad().getId(),
                e.getTrip() != null ? e.getTrip().getId() : null,
                e.getTripStop() != null ? e.getTripStop().getId() : null,
                e.getEventType(),
                e.getPreviousStatus(),
                e.getNewStatus(),
                e.getOccurredAt(),
                e.getLatitude(),
                e.getLongitude(),
                e.getSource(),
                e.getActorId(),
                e.getDocumentId(),
                e.getNote()
        );
    }
}
