package com.company.logicstic.controller.rating;

import com.company.logicstic.domain.rating.RatingQuote;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.rating.RatingQuoteRequest;
import com.company.logicstic.service.rating.RatingQuoteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Báo giá tạm tính khi tạo Load; cùng nhóm quyền được tạo Load (ADMIN, ACCOUNTANT, DISPATCHER). */
@RestController
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','ACCOUNTANT','DISPATCHER')")
public class RatingQuoteController {
    private final RatingQuoteService quotes;

    @PostMapping("/api/rating/quote")
    public ResponseEntity<ApiResponse<RatingQuote>> quote(
            @Valid @RequestBody RatingQuoteRequest body, HttpServletRequest request) {
        String correlation = (String) request.getAttribute("correlationId");
        if (correlation == null) {
            correlation = UUID.randomUUID().toString();
        }
        return ResponseEntity.ok(ApiResponse.success(quotes.quote(body, correlation), request));
    }
}
