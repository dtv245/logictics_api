package com.company.logicstic.controller.payroll;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.payroll.PayPeriodView;
import com.company.logicstic.service.payroll.PayPeriodService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pay-periods")
@RequiredArgsConstructor
public class PayPeriodController {
    private final PayPeriodService service;

    public record Request(
            @NotBlank @Size(max = 50) String periodCode,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            LocalDate paymentDate) {}

    @GetMapping
    public ResponseEntity<ApiResponse<List<PayPeriodView>>> list(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize,
            HttpServletRequest request) {
        var pageable = PaginationValidator.lookupPageRequest(
                page, pageSize, Sort.by("startDate").descending());
        return ResponseEntity.ok(ApiResponse.successPage(service.list(pageable), request));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PayPeriodView>> create(
            @Valid @RequestBody Request body, HttpServletRequest request) {
        PayPeriodView data = service.create(body.periodCode(), body.startDate(), body.endDate(), body.paymentDate());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(data, request));
    }
}
