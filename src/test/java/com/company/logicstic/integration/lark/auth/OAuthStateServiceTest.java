package com.company.logicstic.integration.lark.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

class OAuthStateServiceTest {
    private final LarkProperties properties = new LarkProperties(
            true,
            "cli_test_123",
            "sec_test_secret",
            "http://localhost:5173/auth/callback",
            "https://open.larksuite.com",
            "my-super-secret-jwt-key-with-more-than-256-bits-length!",
            "https://open.larksuite.com",
            Duration.ofHours(8),
            Duration.ofMinutes(15),
            "test-tenant");
    private final OAuthStateService states = new OAuthStateService(properties, new InMemoryOAuthStateStore());

    @Test
    void aStateReturnsThePageItWasCreatedFor() {
        String returnTo = "/dashboard/loads";
        String state = states.createState(returnTo);

        assertThat(state).isNotBlank();
        String validatedReturnTo = states.validateState(state);
        assertThat(validatedReturnTo).isEqualTo(returnTo);
    }

    @Test
    void aTamperedStateIsRejected() {
        assertThatThrownBy(() -> states.validateState("invalid_tampered_state")).isInstanceOf(ApiException.class);
    }

    @Test
    void expiredStateIsRejected() {
        String state = states.createState("/dashboard");
        assertThatThrownBy(() -> states.validateStateAt(
                        state,
                        System.currentTimeMillis() + properties.stateTtl().toMillis() + 1))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("expired"));
    }

    @Test
    void stateCanOnlyBeConsumedOnce() {
        String state = states.createState("/dashboard");
        assertThat(states.validateState(state)).isEqualTo("/dashboard");
        assertThatThrownBy(() -> states.validateState(state))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("already been used"));
    }

    @Test
    void externalReturnToIsRejected() {
        assertThatThrownBy(() -> states.createState("https://attacker.example/"))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void sharedStateStoreRejectsReplayAcrossServiceInstances() {
        var store = new InMemoryOAuthStateStore();
        var first = new OAuthStateService(properties, store);
        var second = new OAuthStateService(properties, store);
        String state = first.createState("/dashboard");

        assertThat(second.validateState(state)).isEqualTo("/dashboard");
        assertThatThrownBy(() -> first.validateState(state))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("already been used"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "//attacker.example",
                "/\\attacker.example",
                "/%5Cattacker.example",
                "/%2F%2Fattacker.example/../",
                "/%255Cattacker.example",
                "javascript:alert(1)"
            })
    void disguisedExternalPagesAreRejected(String returnTo) {
        assertThatThrownBy(() -> states.createState(returnTo))
                .isInstanceOf(ApiException.class)
                .hasMessage("returnTo must be a local application path");
    }
}
