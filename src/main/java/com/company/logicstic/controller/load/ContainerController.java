package com.company.logicstic.controller.load;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.container.ContainerView;
import com.company.logicstic.service.load.ContainerService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only container list. The current terminal comes from the existing
 * {@code containers.current_terminal_id} foreign key; it is never inferred from
 * movement history, which the schema does not record.
 */
@RestController
@RequestMapping("/api/containers")
public class ContainerController {

    private final ContainerService containerService;

    public ContainerController(ContainerService containerService) {
        this.containerService = containerService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<ContainerView>>> search(
            @RequestParam(required = false) UUID currentTerminalId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "createdAt") String orderBy,
            @RequestParam(defaultValue = "true") boolean descending,
            HttpServletRequest request
    ) {
        PagedResponse<ContainerView> data = containerService.search(
                currentTerminalId, page, pageSize, orderBy, descending);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }
}
