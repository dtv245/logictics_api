package com.company.logicstic.ai.provider;

import com.company.logicstic.ai.llm.AiProvider;
import com.company.logicstic.ai.provider.dto.AiProviderDtos;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.service.system.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A company's choice of AI provider and its key. ADMIN only, see SecurityConfig. */
@RestController
@RequestMapping("/api/ai/provider")
@RequiredArgsConstructor
public class AiProviderController {

    private final AiProviderService providers;
    private final CurrentUserService currentUser;
    private final LarkProperties larkProperties;

    @GetMapping
    public ResponseEntity<ApiResponse<AiProviderDtos.SettingsView>> get(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(providers.view(tenantId()), httpRequest));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<AiProviderDtos.SettingsView>> save(
            @Valid @RequestBody AiProviderDtos.SaveRequest request, HttpServletRequest httpRequest) {
        var saved = providers.save(request, currentUser.requireEmployeeId(), tenantId());
        return ResponseEntity.ok(ApiResponse.success(saved, httpRequest));
    }

    @PostMapping("/test")
    public ResponseEntity<ApiResponse<AiProviderDtos.TestResult>> test(
            @Valid @RequestBody AiProviderDtos.TestRequest request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(providers.test(request, tenantId()), httpRequest));
    }

    @DeleteMapping("/keys/{provider}")
    public ResponseEntity<ApiResponse<AiProviderDtos.SettingsView>> removeKey(
            @PathVariable String provider, HttpServletRequest httpRequest) {
        AiProvider known = AiProvider.ofLabel(provider)
                .orElseThrow(() -> new ResourceNotFoundException("AI provider not found: " + provider));
        var left = providers.removeKey(known, currentUser.requireEmployeeId(), tenantId());
        return ResponseEntity.ok(ApiResponse.success(left, httpRequest));
    }

    private String tenantId() {
        return larkProperties.currentTenantOrDefault();
    }
}
