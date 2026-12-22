package com.company.logicstic.controller.rating;

import com.company.logicstic.domain.rating.ContractMileageEvidence;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.rating.ContractMileageRequest;
import com.company.logicstic.service.rating.RatingMileageService;
import com.company.logicstic.service.system.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RatingMileageController {
    private final RatingMileageService mileage;
    private final CurrentUserService currentUser;

    @PostMapping("/api/loads/{id}/rating/contract-mileage")
    public ResponseEntity<ApiResponse<ContractMileageEvidence>> capture(
            @PathVariable UUID id, @Valid @RequestBody ContractMileageRequest body, HttpServletRequest request) {
        UUID actor = currentUser.requireEmployeeId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(mileage.capture(id, body, actor), request));
    }
}
