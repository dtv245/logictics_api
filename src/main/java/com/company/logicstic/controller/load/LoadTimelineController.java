package com.company.logicstic.controller.load;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.load.LoadTimelineResponse;
import com.company.logicstic.service.load.LoadTimelineService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loads/{loadId}")
@RequiredArgsConstructor
public class LoadTimelineController {

    private final LoadTimelineService loadTimelineService;

    @GetMapping("/timeline")
    public ResponseEntity<ApiResponse<LoadTimelineResponse>> getTimeline(
            @PathVariable UUID loadId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize,
            HttpServletRequest request) {
        var pageable = PaginationValidator.pageRequest(
                page, pageSize, Sort.by("occurredAt").descending());
        LoadTimelineResponse data = loadTimelineService.getTimeline(loadId, pageable);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }
}
