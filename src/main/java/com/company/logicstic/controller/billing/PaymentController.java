package com.company.logicstic.controller.billing;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.payment.CreatePaymentRequest;
import com.company.logicstic.dto.payment.PaymentView;
import com.company.logicstic.dto.payment.UpdatePaymentRequest;
import com.company.logicstic.service.billing.PaymentService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<PaymentView>>> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID invoiceId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "recordedAt") String orderBy,
            @RequestParam(defaultValue = "true") boolean descending,
            HttpServletRequest request
    ) {
        PagedResponse<PaymentView> data = paymentService.search(status, invoiceId, page, pageSize, orderBy, descending);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PaymentView>> getById(@PathVariable UUID id, HttpServletRequest request) {
        PaymentView data = paymentService.getById(id);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PaymentView>> create(
            @Valid @RequestBody CreatePaymentRequest body,
            HttpServletRequest request
    ) {
        PaymentView data = paymentService.create(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(data, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<PaymentView>> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdatePaymentRequest body,
            HttpServletRequest request
    ) {
        PaymentView data = paymentService.update(id, body);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<PaymentView>> cancel(
            @PathVariable UUID id,
            @RequestParam String reason,
            HttpServletRequest request
    ) {
        PaymentView data = paymentService.cancel(id, reason);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @DeleteMapping("/{id}")
    @Deprecated
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id, HttpServletRequest request) {
        paymentService.delete(id);
        return ResponseEntity.ok(ApiResponse.success(null, request));
    }
}
