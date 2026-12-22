package com.company.logicstic.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.config.SecurityResponses;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ErrorResponseCompatibilityTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ErrorProbe())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void mvcErrorsKeepLegacyJsonEnvelopeRequestIdAndNoStore() throws Exception {
        mockMvc.perform(get("/legacy-error/not-found").header("X-Request-Id", "error-contract"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().string("X-Request-Id", "error-contract"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("The resource does not exist"))
                .andExpect(jsonPath("$.instance").value("/legacy-error/not-found"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("The resource does not exist"))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.meta.requestId").value("error-contract"));
    }

    @Test
    void internalErrorDoesNotLeakExceptionDetails() throws Exception {
        mockMvc.perform(get("/legacy-error/internal"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("private-internal-detail"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    @Test
    void validationAndConflictErrorsKeepTheEstablishedErrorEnvelope() throws Exception {
        mockMvc.perform(get("/legacy-error/validation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        mockMvc.perform(get("/legacy-error/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("The resource is already in use"))
                .andExpect(jsonPath("$.code").value("RESOURCE_CONFLICT"));
    }

    @Test
    void securityErrorsKeepLegacyJsonMediaTypeAndHeaders() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/loads");
        request.addHeader("X-Request-Id", "security-error-contract");
        MockHttpServletResponse response = new MockHttpServletResponse();

        SecurityResponses.write(
                request, response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "Access is forbidden");

        org.assertj.core.api.Assertions.assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
        org.assertj.core.api.Assertions.assertThat(response.getContentType())
                .isEqualTo(MediaType.APPLICATION_JSON_VALUE);
        org.assertj.core.api.Assertions.assertThat(response.getHeader("X-Request-Id"))
                .isEqualTo("security-error-contract");
        org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control"))
                .isEqualTo("no-store");
        org.assertj.core.api.Assertions.assertThat(response.getContentAsString())
                .contains(
                        "\"type\":\"about:blank\"",
                        "\"status\":403",
                        "\"success\":false",
                        "\"code\":\"FORBIDDEN\"",
                        "\"requestId\":\"security-error-contract\"");
    }

    @RestController
    static class ErrorProbe {
        @GetMapping("/legacy-error/not-found")
        String notFound() {
            throw new ResourceNotFoundException("The resource does not exist");
        }

        @GetMapping("/legacy-error/internal")
        String internal() {
            throw new IllegalStateException("private-internal-detail");
        }

        @GetMapping("/legacy-error/validation")
        String validation() {
            throw new ApiException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "Request validation failed",
                    java.util.List.of(new com.company.logicstic.dto.ApiError("name", "NotBlank", "must not be blank")),
                    java.util.Map.of());
        }

        @GetMapping("/legacy-error/conflict")
        String conflict() {
            throw new com.company.logicstic.exception.ConflictException(
                    "RESOURCE_CONFLICT", "The resource is already in use");
        }
    }
}
