package com.company.logicstic.controller.load;

import java.util.UUID;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.load.LoadItemsView;
import com.company.logicstic.dto.load.ReplaceLoadItemsRequest;
import com.company.logicstic.service.load.LoadItemService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Cargo lines of a load; same roles that may read and edit loads. */
@RestController
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','ACCOUNTANT','DISPATCHER')")
public class LoadItemController {

    private final LoadItemService loadItems;

    @GetMapping("/api/loads/{loadId}/items")
    public ResponseEntity<ApiResponse<LoadItemsView>> list(@PathVariable UUID loadId, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(loadItems.get(loadId), request));
    }

    @PutMapping("/api/loads/{loadId}/items")
    public ResponseEntity<ApiResponse<LoadItemsView>> replace(@PathVariable UUID loadId,
                                                              @Valid @RequestBody ReplaceLoadItemsRequest body,
                                                              HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(loadItems.replace(loadId, body.items()), request));
    }
}
