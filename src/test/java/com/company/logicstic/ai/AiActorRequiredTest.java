package com.company.logicstic.ai;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.dispatch.AiDispatchController;
import com.company.logicstic.ai.dispatch.AiDispatchService;
import com.company.logicstic.ai.gap.AiGapController;
import com.company.logicstic.ai.gap.AiGapService;
import com.company.logicstic.ai.provider.AiProviderService;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.service.system.CurrentUserService;
import com.company.logicstic.tenancy.TenantContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** AI commands are recorded under an employee, so a user without an employee profile may not run them. */
class AiActorRequiredTest {
    private static final String TENANT = "tenant-a";
    private static final UUID ID = UUID.randomUUID();

    private final AiDispatchService dispatch = mock(AiDispatchService.class);
    private final AiGapService gaps = mock(AiGapService.class);
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var currentUser = new CurrentUserService(employees);
        var lark = new LarkProperties(
                false,
                null,
                null,
                null,
                "a-secure-custom-32-byte-secret-for-test-suite",
                null,
                null,
                null,
                null,
                TENANT,
                null,
                null);
        mvc = MockMvcBuilders.standaloneSetup(
                        new AiDispatchController(
                                dispatch, currentUser, lark, AiProperties.defaults(), mock(AiProviderService.class)),
                        new AiGapController(gaps, currentUser, lark))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        TenantContext.setTenantId(TENANT);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        "dispatcher@example.test", null, List.of(new SimpleGrantedAuthority("ROLE_DISPATCHER"))));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
                    /api/ai/dispatch/runs                  | {"loadId":"3f2b8c0e-7d61-4a55-9f0a-1c2d3e4f5a6b"}
                    /api/ai/dispatch/decisions/{id}/approve | {"notes":"ok"}
                    /api/ai/dispatch/decisions/{id}/reject  | {"reason":"too far"}
                    /api/ai/dispatch/sessions/{id}/cancel   | {}
                    /api/ai/loads/{id}/rerun                | {"target":"both"}
                    /api/ai/gaps/{id}/dismiss               | {"reason":"known"}
                    /api/ai/gaps/{id}/answer                | {"value":"12","confirmProposed":false}
                    """)
    void commandsWithoutAnEmployeeProfileAre403AndReachNoService(String path, String body) throws Exception {
        when(employees.findByEmail("dispatcher@example.test")).thenReturn(Optional.empty());
        mvc.perform(post(path.replace("{id}", ID.toString()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(dispatch, gaps);
    }

    @Test
    void commandsAreRecordedUnderTheSignedInEmployee() throws Exception {
        var employee = new Employee();
        employee.setId(UUID.randomUUID());
        when(employees.findByEmail("dispatcher@example.test")).thenReturn(Optional.of(employee));
        mvc.perform(post("/api/ai/dispatch/decisions/{id}/approve", ID)).andExpect(status().isOk());
        verify(dispatch).approveDecision(eq(ID), any(), eq(employee.getId()), eq(TENANT));
    }
}
