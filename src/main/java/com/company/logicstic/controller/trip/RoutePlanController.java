package com.company.logicstic.controller.trip;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.routing.RoutePreviewRequest;
import com.company.logicstic.dto.routing.RoutePreviewView;
import com.company.logicstic.service.routing.RoutePreviewService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only route preview. The path is under {@code /api/trips/**} so the existing
 * ADMIN/DISPATCHER trip authorization applies and no security rule is widened.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RoutePlanController {

    private final RoutePreviewService routePreviewService;

    @PostMapping("/trips/{tripId}/route-preview")
    public ResponseEntity<ApiResponse<RoutePreviewView>> preview(
            @PathVariable UUID tripId,
            @Valid @RequestBody(required = false) RoutePreviewRequest requestBody,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                routePreviewService.preview(tripId, requestBody), request));
    }
}
