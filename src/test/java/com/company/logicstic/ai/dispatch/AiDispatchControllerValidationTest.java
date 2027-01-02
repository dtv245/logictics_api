package com.company.logicstic.ai.dispatch;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.dispatch.dto.AiDispatchDtos;
import com.company.logicstic.ai.provider.AiProviderService;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.service.system.CurrentUserService;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AiDispatchControllerValidationTest {

    private final AiDispatchService dispatchService = mock(AiDispatchService.class);
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final LarkProperties larkProperties = new LarkProperties(
            false,
            null,
            null,
            null,
            "https://open.larksuite.com",
            null,
            "https://open.larksuite.com",
            null,
            null,
            "test-tenant",
            "",
            "");
    private final AiProperties aiProperties = AiProperties.defaults();

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        AiDispatchController controller = new AiDispatchController(
                dispatchService, currentUser, larkProperties, aiProperties, mock(AiProviderService.class));
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void approveDecisionAcceptsOmittedBody() throws Exception {
        UUID decisionId = UUID.randomUUID();
        when(dispatchService.approveDecision(eq(decisionId), eq(null), any(), any()))
                .thenReturn(stubSuggestion(decisionId));

        mvc.perform(post("/api/ai/dispatch/decisions/{id}/approve", decisionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void approveDecisionAcceptsValidNotes() throws Exception {
        UUID decisionId = UUID.randomUUID();
        when(dispatchService.approveDecision(eq(decisionId), eq("Looks good"), any(), any()))
                .thenReturn(stubSuggestion(decisionId));

        mvc.perform(post("/api/ai/dispatch/decisions/{id}/approve", decisionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Looks good\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void approveDecisionRejectsNotesExceeding2000Chars() throws Exception {
        UUID decisionId = UUID.randomUUID();
        String overlongNotes = "x".repeat(2001);

        mvc.perform(post("/api/ai/dispatch/decisions/{id}/approve", decisionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"" + overlongNotes + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("notes")));

        verifyNoInteractions(dispatchService);
    }

    @Test
    void rejectDecisionRejectsBlankReason() throws Exception {
        UUID decisionId = UUID.randomUUID();

        mvc.perform(post("/api/ai/dispatch/decisions/{id}/reject", decisionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("reason")));

        verifyNoInteractions(dispatchService);
    }

    private static AiDispatchDtos.Suggestion stubSuggestion(UUID id) {
        return new AiDispatchDtos.Suggestion(
                id,
                1,
                UUID.randomUUID(),
                "TRUCK-1",
                UUID.randomUUID(),
                "Driver 1",
                BigDecimal.ONE,
                "HIGH",
                "Reasoning",
                null,
                "APPROVED");
    }
}
