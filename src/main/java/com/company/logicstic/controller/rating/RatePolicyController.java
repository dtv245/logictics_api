package com.company.logicstic.controller.rating;

import com.company.logicstic.domain.rating.RateRule;
import com.company.logicstic.domain.rating.RatingContract;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.rating.RateRuleRequest;
import com.company.logicstic.dto.rating.RatingContractRequest;
import com.company.logicstic.service.rating.RatePolicyService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Authoring only: never calculates or accepts a financial rating. */
@RestController
@RequestMapping("/api/rating")
@RequiredArgsConstructor
public class RatePolicyController {
    private final RatePolicyService policies;
    private final CurrentUserService currentUser;

    @PostMapping("/contracts")
    public ResponseEntity<ApiResponse<RatingContract>> createContract(
            @Valid @RequestBody RatingContractRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(policies.createContract(body, currentUser.requireEmployeeId()), request));
    }

    @PostMapping("/contracts/{id}/versions")
    public ResponseEntity<ApiResponse<RatingContract>> contractVersion(
            @PathVariable UUID id,
            @RequestParam int expectedVersion,
            @Valid @RequestBody RatingContractRequest body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        policies.newContractVersion(id, expectedVersion, body, currentUser.requireEmployeeId()),
                        request));
    }

    @GetMapping("/contracts/{id}/versions/{version}")
    public ResponseEntity<ApiResponse<RatingContract>> getContract(
            @PathVariable UUID id, @PathVariable int version, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(policies.getContract(id, version), request));
    }

    @PostMapping("/rules")
    public ResponseEntity<ApiResponse<RateRule>> createRule(
            @Valid @RequestBody RateRuleRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(policies.createRule(body, currentUser.requireEmployeeId()), request));
    }

    @PostMapping("/rules/{id}/versions")
    public ResponseEntity<ApiResponse<RateRule>> ruleVersion(
            @PathVariable UUID id,
            @RequestParam int expectedVersion,
            @Valid @RequestBody RateRuleRequest body,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        policies.newRuleVersion(id, expectedVersion, body, currentUser.requireEmployeeId()), request));
    }

    @GetMapping("/rules/{id}/versions/{version}")
    public ResponseEntity<ApiResponse<RateRule>> getRule(
            @PathVariable UUID id, @PathVariable int version, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(policies.getRule(id, version), request));
    }
}
