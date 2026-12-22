package com.company.logicstic.controller.billing;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.invoice.InvoiceLineView;
import com.company.logicstic.service.billing.InvoiceService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only invoice lines; rated lines are produced by billing commands, never edited here. */
@RestController
@RequestMapping("/api/invoices")
@RequiredArgsConstructor
public class InvoiceLineController {

    private final InvoiceService invoices;

    @GetMapping("/{id}/lines")
    public ResponseEntity<ApiResponse<List<InvoiceLineView>>> list(@PathVariable UUID id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(invoices.lines(id), request));
    }
}
