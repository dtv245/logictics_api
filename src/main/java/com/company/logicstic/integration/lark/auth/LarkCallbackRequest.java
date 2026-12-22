package com.company.logicstic.integration.lark.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;

public record LarkCallbackRequest(String code, String state, String error, String errorDescription, String returnTo) {
    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Supply code and state, or a provider error")
    public boolean isAuthorizationOutcomeValid() {
        return error != null && !error.isBlank()
                || code != null && !code.isBlank() && state != null && !state.isBlank();
    }
}
