package com.company.logicstic.controller.load;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.load.LoadOperationalRiskView;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.service.load.LoadOperationalReadService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only dispatch-board endpoints. Existing load CRUD routes remain unchanged. */
@RestController
@RequestMapping("/api/loads/dispatch-board")
public class LoadOperationalController {

    private final LoadOperationalReadService service;

    public LoadOperationalController(LoadOperationalReadService service) {
        this.service = service;
    }

    @GetMapping("/risk")
    public ResponseEntity<ApiResponse<PagedResponse<LoadOperationalRiskView>>> findAtRisk(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(service.findAtRisk(page, pageSize), request));
    }

    @GetMapping("/unassigned")
    public ResponseEntity<ApiResponse<PagedResponse<LoadView>>> findUnassigned(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(service.findUnassigned(page, pageSize), request));
    }
}
