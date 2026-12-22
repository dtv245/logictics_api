package com.company.logicstic.controller.optimization;

import com.company.logicstic.domain.optimization.OptimizationAudit.PublishedPolicy;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.service.optimization.OptimizationPolicyService;
import com.company.logicstic.service.optimization.OptimizationPolicyService.PublishRequest;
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
@RequestMapping("/api/optimization/policies")
@RequiredArgsConstructor
public class OptimizationPolicyController {
    private final OptimizationPolicyService policies;
    private final CurrentUserService currentUser;

    @PostMapping
    public ResponseEntity<ApiResponse<PublishedPolicy>> publish(
            @Valid @RequestBody PublishRequest body, HttpServletRequest request) {
        UUID actor = currentUser.requireEmployeeId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(policies.publish(body, actor), request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PublishedPolicy>> get(@PathVariable UUID id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(policies.get(id), request));
    }
}
