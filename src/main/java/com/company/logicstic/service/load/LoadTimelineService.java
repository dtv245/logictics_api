package com.company.logicstic.service.load;

import com.company.logicstic.dto.load.LoadEventView;
import com.company.logicstic.dto.load.LoadTimelineResponse;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadEvent;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.LoadEventRepository;
import com.company.logicstic.repository.LoadRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoadTimelineService {

    private final LoadRepository loadRepository;
    private final LoadEventRepository loadEventRepository;

    @Transactional(readOnly = true)
    public LoadTimelineResponse getTimeline(UUID loadId, Pageable pageable) {
        Load load = loadRepository
                .findById(loadId)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));

        Page<LoadEventView> events =
                loadEventRepository.findPageByLoadId(loadId, pageable).map(this::toEventView);

        return new LoadTimelineResponse(
                load.getId(),
                load.getNumber() != null ? String.valueOf(load.getNumber()) : null,
                load.getStatus(),
                events.getContent(),
                com.company.logicstic.dto.PageInfo.ofOneBased(events));
    }

    @Transactional(readOnly = true)
    public LoadTimelineResponse getTimeline(UUID loadId) {
        Pageable firstPage = org.springframework.data.domain.PageRequest.of(
                0,
                100,
                org.springframework.data.domain.Sort.by("occurredAt")
                        .descending()
                        .and(org.springframework.data.domain.Sort.by("id")));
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
                e.getNote());
    }
}
