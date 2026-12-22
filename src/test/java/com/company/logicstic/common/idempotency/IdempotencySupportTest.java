package com.company.logicstic.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.GlobalExceptionHandler;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class IdempotencySupportTest {
    @Test
    void acceptsKeysAtBothLengthBoundariesAndAllowedCharacters() {
        assertThat(IdempotencyKeyValidator.validateOptional("12345678")).contains("12345678");
        String maximumLengthKey = "A_z-9" + "x".repeat(123);
        assertThat(maximumLengthKey).hasSize(128);
        assertThat(IdempotencyKeyValidator.validateOptional(maximumLengthKey)).contains(maximumLengthKey);
    }

    @Test
    void rejectsKeysThatAreTooShortTooLongOrContainDisallowedCharacters() {
        assertInvalidKey("1234567");
        assertInvalidKey("x".repeat(129));
        assertInvalidKey("abc1234*");
        assertInvalidKey("1234 678");
    }

    @Test
    void invalidKeyUsesTheExistingBadRequestProblemEnvelope() {
        ApiException exception = Assertions.catchThrowableOfType(
                () -> IdempotencyKeyValidator.validateOptional("bad key"), ApiException.class);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/loads");

        var response = new GlobalExceptionHandler().handleApiException(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo(IdempotencyKeyValidator.INVALID_KEY_CODE);
        assertThat(response.getBody().errors()).hasSize(1);
        assertThat(response.getBody().errors().get(0).field()).isEqualTo("Idempotency-Key");
    }

    @Test
    void anAbsentKeyIsAccepted() {
        assertThat(IdempotencyKeyValidator.validateOptional(null)).isEmpty();
    }

    private static void assertInvalidKey(String key) {
        assertThatThrownBy(() -> IdempotencyKeyValidator.validateOptional(key))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getCode()).isEqualTo(IdempotencyKeyValidator.INVALID_KEY_CODE);
                    assertThat(exception.getErrors()).hasSize(1);
                    assertThat(exception.getErrors().get(0).field()).isEqualTo("Idempotency-Key");
                });
    }
}
