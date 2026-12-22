package com.company.logicstic.controller.optimization;

import com.company.logicstic.domain.optimization.OptimizationEvidence.Kind;
import com.company.logicstic.domain.optimization.OptimizationQualifiedInput.Captured;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.service.optimization.OptimizationQualifiedInputService;
import com.company.logicstic.service.optimization.OptimizationQualifiedInputService.CaptureRequest;
import com.company.logicstic.service.system.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/optimization/qualified-inputs")
@RequiredArgsConstructor
public class OptimizationQualifiedInputController {
    private final OptimizationQualifiedInputService inputs;
    private final CurrentUserService currentUser;

    @PostMapping
    public ResponseEntity<ApiResponse<Captured>> capture(
            @Valid @RequestBody CaptureRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(inputs.capture(body, currentUser.requireEmployeeId()), request));
    }

    @PostMapping("/forecasts")
    public ResponseEntity<ApiResponse<Captured>> forecast(
            @Valid @RequestBody CaptureRequest body, HttpServletRequest request) {
        if (body == null || body.kind() != Kind.FORECAST_COST) {
            throw new BadRequestException(
                    "FORECAST_COST_INCOMPLETE", "Accounting endpoint captures approved forecasts only");
        }
        return capture(body, request);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Captured>> get(@PathVariable UUID id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(inputs.get(id), request));
    }
}
