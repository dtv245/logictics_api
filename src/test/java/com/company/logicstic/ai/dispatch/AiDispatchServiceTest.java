package com.company.logicstic.ai.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.ai.config.AiDispatchProperties;
import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.dispatch.dto.AiDispatchDtos;
import com.company.logicstic.ai.dispatch.evidence.DispatchEvidenceService;
import com.company.logicstic.ai.gap.AiGapService;
import com.company.logicstic.ai.llm.AiProvider;
import com.company.logicstic.ai.llm.DeterministicFakeLlmProvider;
import com.company.logicstic.ai.llm.LlmClient;
import com.company.logicstic.ai.llm.LlmProviderException;
import com.company.logicstic.ai.llm.LlmSelector;
import com.company.logicstic.ai.llm.PromptBuilder;
import com.company.logicstic.entity.AiDispatchDecision;
import com.company.logicstic.entity.AiDispatchSession;
import com.company.logicstic.entity.AiLoadGap;
import com.company.logicstic.entity.AiRun;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.AiDispatchDecisionRepository;
import com.company.logicstic.repository.AiDispatchSessionRepository;
import com.company.logicstic.repository.AiLoadGapRepository;
import com.company.logicstic.repository.AiRunRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.trip.TripPlacementService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class AiDispatchServiceTest {

    @Mock
    private AiDispatchSessionRepository sessionRepository;

    @Mock
    private AiDispatchDecisionRepository decisionRepository;

    @Mock
    private LoadRepository loadRepository;

    @Mock
    private TruckRepository truckRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AiGapService gapService;

    @Mock
    private TripPlacementService tripPlacement;

    @Mock
    private AiLoadGapRepository gapRepository;

    @Mock
    private AiRunRepository runRepository;

    @Mock
    private DispatchEvidenceService dispatchEvidenceService;

    private DeterministicFakeLlmProvider fakeLlm;
    private PromptBuilder promptBuilder;
    private AiProperties properties;
    private AiDispatchProperties dispatchProperties;
    private AiDispatchService service;
    private AiProvider provider = AiProvider.GROQ;

    @BeforeEach
    void setUp() {
        fakeLlm = new DeterministicFakeLlmProvider();
        promptBuilder = new PromptBuilder();
        properties = new AiProperties(true, true, false, 30, 5, 3, "Anthropic", "claude-haiku-4-5", "", "", 4096, 15);
        // Most tests exercise the approval path itself, so unlock the gate here.
        // The disabled-gate case is covered explicitly below.
        dispatchProperties = dispatchProperties(true);
        service = service(fakeLlm, dispatchProperties, new RecordingTransactionManager());
        lenient()
                .when(dispatchEvidenceService.evaluate(any(), any(), any()))
                .thenReturn(new DispatchEvidenceService.Assessment(
                        List.of(), List.of("Thiếu dữ liệu định tuyến đã xác thực.")));
    }

    private static AiDispatchProperties dispatchProperties(boolean approvalEnabled) {
        return new AiDispatchProperties(
                true,
                approvalEnabled,
                10,
                20,
                4000,
                Duration.ofMinutes(30),
                Duration.ofHours(24),
                Duration.ofSeconds(45),
                2048,
                BigDecimal.valueOf(0.2),
                "Anthropic",
                List.of("Anthropic"),
                Map.of(),
                Map.of());
    }

    private void rebindService(AiDispatchProperties props) {
        service = service(fakeLlm, props, new RecordingTransactionManager());
    }

    private AiDispatchService service(
            LlmClient llm, AiDispatchProperties dispatch, PlatformTransactionManager transactions) {
        return new AiDispatchService(
                sessionRepository,
                decisionRepository,
                loadRepository,
                truckRepository,
                employeeRepository,
                gapService,
                // As the server default does: only Groq reranks, every other name keeps the deterministic order.
                tenant -> properties.llmRerankEnabled()
                        ? Optional.of(new LlmSelector.Selection(provider, properties.activeModel(), llm))
                        : Optional.empty(),
                promptBuilder,
                properties,
                dispatch,
                tripPlacement,
                gapRepository,
                runRepository,
                dispatchEvidenceService,
                JsonMapper.builder().build(),
                transactions);
    }

    @Test
    @DisplayName("runDispatch locks Autonomous mode and throws AUTONOMOUS_MODE_LOCKED")
    void runDispatch_autonomousLocked() {
        var req = new AiDispatchDtos.RunRequest(UUID.randomUUID(), "Autonomous", 5, "instruction");
        ApiException ex =
                assertThrows(ApiException.class, () -> service.runDispatch(req, UUID.randomUUID(), "tenant-1"));
        assertEquals("AUTONOMOUS_MODE_LOCKED", ex.getCode());
    }

    @Test
    @DisplayName("runDispatch blocks when load has open BLOCKING gaps")
    void runDispatch_blockedByGap() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";

        Load load = new Load();
        load.setId(loadId);

        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapService.hasBlockingGaps(loadId, tenantId)).thenReturn(true);

        var req = new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null);
        ApiException ex = assertThrows(ApiException.class, () -> service.runDispatch(req, UUID.randomUUID(), tenantId));
        assertEquals("BLOCKED_BY_GAP", ex.getCode());
    }

    @Test
    @DisplayName("runDispatch does not create recommendations without qualified evidence")
    void runDispatch_success() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";

        Load load = new Load();
        load.setId(loadId);
        load.setNumber(1001L);
        load.setDistance(400.0);
        load.setDeliveryCostAmount(BigDecimal.valueOf(1800.00));

        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("John");
        driver.setLastName("Doe");

        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber("TRK-101");
        truck.setStatus("AVAILABLE");
        truck.setMainDriver(driver);

        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapService.hasBlockingGaps(loadId, tenantId)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AiDispatchSession.class))).thenAnswer(i -> {
            AiDispatchSession s = i.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });

        var req = new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, "Optimize deadhead");
        var result = service.runDispatch(req, UUID.randomUUID(), tenantId);

        assertNotNull(result);
        assertEquals("COMPLETED", result.status());
        assertTrue(result.suggestions().isEmpty());
        assertEquals("evidence_unavailable", result.rankingSource());
        assertNull(result.modelUsed());
        assertTrue(result.summary().contains("Thiếu dữ liệu định tuyến"));
        // Fake provider token counts are fixtures and must never be persisted.
        assertEquals(0, result.tokensUsed().input());
        assertEquals(0, result.tokensUsed().output());
        assertEquals(0, result.tokensUsed().total());
        assertFalse(result.tokensUsed().measured());
        assertEquals(0, BigDecimal.ZERO.compareTo(result.estimatedCostUsd()));
        verify(sessionRepository).saveAndFlush(any(AiDispatchSession.class));
        verify(decisionRepository, never()).save(any(AiDispatchDecision.class));
        ArgumentCaptor<AiRun> auditCaptor = ArgumentCaptor.forClass(AiRun.class);
        verify(runRepository).save(auditCaptor.capture());
        assertEquals("FALLBACK", auditCaptor.getValue().getStatus());
        assertEquals("evidence_unavailable", auditCaptor.getValue().getPromptVersion());
        assertEquals(loadId, auditCaptor.getValue().getLoadId());
        assertEquals(result.summary(), auditCaptor.getValue().getResultSummary());
    }

    @Test
    @DisplayName("runDispatch does not call LLM without qualified evidence")
    void runDispatch_doesNotCallLlmWithoutQualifiedEvidence() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";

        Load load = new Load();
        load.setId(loadId);
        load.setNumber(1002L);

        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("Jane");
        driver.setLastName("Smith");

        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber("TRK-202");
        truck.setStatus("AVAILABLE");
        truck.setMainDriver(driver);

        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapService.hasBlockingGaps(loadId, tenantId)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AiDispatchSession.class))).thenAnswer(i -> {
            AiDispatchSession s = i.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });

        LlmClient llm = mock(LlmClient.class);
        service = service(llm, dispatchProperties, new RecordingTransactionManager());

        var req = new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null);
        var result = service.runDispatch(req, UUID.randomUUID(), tenantId);

        assertNotNull(result);
        assertEquals("evidence_unavailable", result.rankingSource());
        assertEquals("COMPLETED", result.status());
        assertEquals("FALLBACK", result.runStatus());
        assertEquals("EVIDENCE_UNAVAILABLE", result.resultCode());
        assertTrue(result.suggestions().isEmpty());
        verifyNoInteractions(llm);
    }

    @Test
    @DisplayName("runDispatch persists deterministic evidence-backed suggestions when candidate evidence is ready")
    void runDispatch_persistsDeterministicCandidate() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("Lan");
        driver.setLastName("Nguyen");
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber("TRK-REAL-1");
        truck.setMainDriver(driver);
        Load load = new Load();
        load.setId(loadId);
        load.setNumber(1003L);
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapService.hasBlockingGaps(loadId, tenantId)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AiDispatchSession.class))).thenAnswer(i -> {
            AiDispatchSession session = i.getArgument(0);
            session.setId(UUID.randomUUID());
            return session;
        });
        when(decisionRepository.save(any(AiDispatchDecision.class))).thenAnswer(i -> {
            AiDispatchDecision decision = i.getArgument(0);
            decision.setId(UUID.randomUUID());
            return decision;
        });
        var candidate = new DispatchEvidenceService.Candidate(
                truck,
                4.0,
                84.0,
                Duration.ofHours(2),
                OffsetDateTime.now().plusHours(4),
                480,
                new BigDecimal("42.00"),
                "USD",
                new BigDecimal("100.00"),
                "{\"source\":\"configured routing and DB\"}",
                "ETA lấy từ tuyến; đơn giá theo policy đã lưu.");
        when(dispatchEvidenceService.evaluate(eq(load), any(), eq(5)))
                .thenReturn(new DispatchEvidenceService.Assessment(
                        List.of(candidate), List.of("Chưa có cấu hình nhiên liệu/tiêu hao xe.")));
        LlmClient llm = mock(LlmClient.class);
        service = service(llm, dispatchProperties, new RecordingTransactionManager());

        var result = service.runDispatch(
                new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null), UUID.randomUUID(), tenantId);

        assertEquals("deterministic_evidence_v1", result.rankingSource());
        assertEquals("LLM_UNAVAILABLE", result.resultCode());
        assertEquals("SUCCESS", result.runStatus());
        assertEquals(1, result.suggestions().size());
        assertEquals(truck.getId(), result.suggestions().getFirst().truckId());
        verify(decisionRepository)
                .save(argThat(d -> "Suggested".equals(d.getStatus())
                        && "deterministic_dispatch_v1".equals(d.getToolName())
                        && d.getToolInput().contains("configured routing")));
        verifyNoInteractions(llm);
    }

    @ParameterizedTest
    @CsvSource({
        "GROQ, groq_llm_evidence_rerank_v1, groq_dispatch_rerank_v1, GROQ_RERANKED",
        "GEMINI, gemini_llm_evidence_rerank_v1, gemini_dispatch_rerank_v1, GEMINI_RERANKED"
    })
    @DisplayName("runDispatch lets the chosen LLM rerank only evidence-qualified candidates")
    void runDispatch_reranksQualifiedCandidates(
            AiProvider chosen, String rankingSource, String toolName, String resultCode) {
        provider = chosen;
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";
        qualifiedCandidate(loadId, tenantId);
        LlmClient llm = mock(LlmClient.class);
        when(llm.chat(any(LlmClient.Request.class)))
                .thenReturn(new LlmClient.Response(
                        "{\"summary\":\"Groq đã xếp hạng ứng viên.\",\"rankings\":[{\"rank\":1,\"confidence\":\"HIGH\",\"reasoning\":\"Phù hợp nhất theo ETA và chi phí.\"}]}",
                        List.of(),
                        90,
                        40,
                        "openai/gpt-oss-20b"));
        service = service(llm, dispatchProperties, new RecordingTransactionManager());

        var result = service.runDispatch(
                new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null), UUID.randomUUID(), tenantId);

        assertEquals(rankingSource, result.rankingSource());
        assertEquals(resultCode, result.resultCode());
        assertEquals("openai/gpt-oss-20b", result.modelUsed());
        assertTrue(result.tokensUsed().measured());
        assertEquals("HIGH", result.suggestions().getFirst().confidence());
        assertEquals(
                "Phù hợp nhất theo ETA và chi phí.",
                result.suggestions().getFirst().reasoning());
        verify(llm).chat(any(LlmClient.Request.class));
        verify(decisionRepository)
                .save(argThat(d ->
                        toolName.equals(d.getToolName()) && d.getToolOutput().contains("HIGH")));
    }

    @Test
    @DisplayName("runDispatch keeps the deterministic order and says so when the chosen LLM fails")
    void runDispatch_keepsDeterministicOrderWhenTheLlmFails() {
        provider = AiProvider.GEMINI;
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";
        qualifiedCandidate(loadId, tenantId);
        LlmClient llm = mock(LlmClient.class);
        when(llm.chat(any(LlmClient.Request.class)))
                .thenThrow(new LlmProviderException(provider, LlmProviderException.Reason.KEY_REJECTED));
        service = service(llm, dispatchProperties, new RecordingTransactionManager());

        var result = service.runDispatch(
                new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null), UUID.randomUUID(), tenantId);

        assertEquals("deterministic_evidence_v1", result.rankingSource());
        assertEquals("LLM_UNAVAILABLE", result.resultCode());
        assertNull(result.modelUsed());
        assertTrue(result.summary().startsWith("Gemini chưa thể xếp hạng lại"));
        assertEquals("DETERMINISTIC", result.suggestions().getFirst().confidence());
        verify(decisionRepository).save(argThat(d -> "deterministic_dispatch_v1".equals(d.getToolName())));
    }

    /** One truck with verified evidence, and Groq or Gemini switched on. */
    private void qualifiedCandidate(UUID loadId, String tenantId) {
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("Lan");
        driver.setLastName("Nguyen");
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber("TRK-LLM-1");
        truck.setMainDriver(driver);
        Load load = new Load();
        load.setId(loadId);
        load.setNumber(1004L);
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapService.hasBlockingGaps(loadId, tenantId)).thenReturn(false);
        when(sessionRepository.saveAndFlush(any(AiDispatchSession.class))).thenAnswer(i -> {
            AiDispatchSession session = i.getArgument(0);
            session.setId(UUID.randomUUID());
            return session;
        });
        when(decisionRepository.save(any(AiDispatchDecision.class))).thenAnswer(i -> {
            AiDispatchDecision decision = i.getArgument(0);
            decision.setId(UUID.randomUUID());
            return decision;
        });
        var candidate = new DispatchEvidenceService.Candidate(
                truck,
                4.0,
                84.0,
                Duration.ofHours(2),
                OffsetDateTime.now().plusHours(4),
                480,
                new BigDecimal("42.00"),
                "USD",
                new BigDecimal("100.00"),
                "{\"source\":\"verified routing and DB\"}",
                "ETA theo tuyến đã xác minh.");
        when(dispatchEvidenceService.evaluate(eq(load), any(), eq(5)))
                .thenReturn(new DispatchEvidenceService.Assessment(List.of(candidate), List.of()));
        properties = new AiProperties(
                true,
                true,
                false,
                30,
                5,
                3,
                "Groq",
                "openai/gpt-oss-20b",
                "test-key",
                "https://api.groq.com/openai/v1",
                512,
                15);
    }

    @Test
    @DisplayName("stored deterministic decision keeps its evidence metrics when read again")
    void decisionRead_restoresStoredDeterministicEvidence() {
        UUID decisionId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";
        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setTruckId(truckId);
        decision.setStatus("Suggested");
        decision.setToolName("deterministic_dispatch_v1");
        decision.setToolOutput(
                "{\"rank\":2,\"score\":87.25,\"deadheadMiles\":4.5,\"hosRemainingHours\":7.0,\"confidence\":\"DETERMINISTIC\"}");
        decision.setReasoning("ETA theo dịch vụ định tuyến; HOS theo ELD.");
        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setNumber("TRK-1");
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("Lan");
        driver.setLastName("Nguyen");
        truck.setMainDriver(driver);
        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(decisionRepository.save(decision)).thenReturn(decision);
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

        AiDispatchDtos.Suggestion suggestion =
                service.rejectDecision(decisionId, "Chọn chuyến khác", UUID.randomUUID(), tenantId);

        assertEquals(2, suggestion.rank());
        assertEquals(new BigDecimal("87.25"), suggestion.score());
        assertEquals(4.5, suggestion.metrics().deadheadMiles());
        assertEquals(7.0, suggestion.metrics().hosRemainingHours());
        assertEquals("ETA theo dịch vụ định tuyến; HOS theo ELD.", suggestion.reasoning());
    }

    @Test
    @DisplayName("approveDecision revalidates truck and fails with FEASIBILITY_FAILED if truck is in maintenance")
    void approveDecision_revalidationFailsMaintenance() {
        UUID decisionId = UUID.randomUUID();
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");
        decision.setLoadId(loadId);
        decision.setTruckId(truckId);

        Load load = new Load();
        load.setId(loadId);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("MAINTENANCE"); // Revalidation failure

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decisionId, "Approve note", UUID.randomUUID(), tenantId));
        assertEquals("FEASIBILITY_FAILED", ex.getCode());
        assertEquals("Failed", decision.getStatus());
        verify(decisionRepository).save(decision);
    }

    @Test
    @DisplayName("approveDecision puts the load on a trip of the truck and names that trip")
    void approveDecision_success() {
        UUID decisionId = UUID.randomUUID();
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");
        decision.setLoadId(loadId);
        decision.setTruckId(truckId);

        Load load = new Load();
        load.setId(loadId);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setNumber("TRK-555");
        truck.setStatus("AVAILABLE");

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));
        when(decisionRepository.save(any(AiDispatchDecision.class))).thenAnswer(i -> i.getArgument(0));
        UUID tripId = UUID.randomUUID();
        when(tripPlacement.place(load, truck)).thenReturn(tripId);

        var suggestion = service.approveDecision(decisionId, "All good", UUID.randomUUID(), tenantId);

        assertEquals("Executed", decision.getStatus());
        assertEquals(tripId, decision.getTripId());
        assertEquals(tripId, suggestion.tripId());
    }

    @Test
    @DisplayName("a refusal by the trip commands leaves the suggestion open")
    void approveDecision_refusedByTheTrip_keepsTheSuggestion() {
        String tenantId = "tenant-1";
        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(UUID.randomUUID());
        decision.setStatus("Suggested");
        decision.setLoadId(UUID.randomUUID());
        decision.setTruckId(UUID.randomUUID());
        Load load = new Load();
        Truck truck = new Truck();
        truck.setId(decision.getTruckId());
        when(decisionRepository.findByIdAndTenantId(decision.getId(), tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(decision.getLoadId())).thenReturn(Optional.of(load));
        when(truckRepository.findById(decision.getTruckId())).thenReturn(Optional.of(truck));
        when(tripPlacement.place(load, truck))
                .thenThrow(new ApiException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "LOAD_ADDRESS_INCOMPLETE",
                        "The load's address is incomplete"));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decision.getId(), "Note", UUID.randomUUID(), tenantId));

        assertEquals("LOAD_ADDRESS_INCOMPLETE", ex.getCode());
        assertEquals("Suggested", decision.getStatus());
        verify(decisionRepository, never()).save(any());
    }

    @Test
    @DisplayName("approveDecision called on already processed decision throws DECISION_NOT_PENDING")
    void approveDecision_secondTime_throwsDecisionNotPending() {
        UUID decisionId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Executed"); // already executed

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));

        ApiException ex = assertThrows(
                ApiException.class, () -> service.approveDecision(decisionId, "Note", UUID.randomUUID(), tenantId));
        assertEquals("DECISION_NOT_PENDING", ex.getCode());
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("Executed", ex.getParams().get("currentStatus"));
        assertEquals("Suggested", ex.getParams().get("expectedStatus"));
        verify(tripPlacement, never()).place(any(), any());
    }

    @Test
    @DisplayName("rejectDecision on non-Suggested decision throws 422 DECISION_NOT_PENDING with params")
    void rejectDecision_nonSuggested_throwsDecisionNotPending() {
        UUID decisionId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Rejected");

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.rejectDecision(decisionId, "Another reason", UUID.randomUUID(), tenantId));
        assertEquals("DECISION_NOT_PENDING", ex.getCode());
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertEquals("Rejected", ex.getParams().get("currentStatus"));
        assertEquals("Suggested", ex.getParams().get("expectedStatus"));
    }

    @Test
    @DisplayName("approveDecision fails if truck is OUT_OF_SERVICE")
    void approveDecision_revalidationFailsOutOfService() {
        UUID decisionId = UUID.randomUUID();
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");
        decision.setLoadId(loadId);
        decision.setTruckId(truckId);

        Load load = new Load();
        load.setId(loadId);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("OUT_OF_SERVICE");

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decisionId, "Approve note", UUID.randomUUID(), tenantId));
        assertEquals("FEASIBILITY_FAILED", ex.getCode());
        assertEquals("Failed", decision.getStatus());
        verify(decisionRepository).save(decision);
    }

    @Test
    @DisplayName("approveDecision fails if load weight exceeds truck capacity")
    void approveDecision_revalidationFailsWeightCapacity() {
        UUID decisionId = UUID.randomUUID();
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");
        decision.setLoadId(loadId);
        decision.setTruckId(truckId);

        Load load = new Load();
        load.setId(loadId);
        load.setWeightLbs(45000.0);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");
        truck.setVehicleCapacity(20000);

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decisionId, "Approve note", UUID.randomUUID(), tenantId));
        assertEquals("FEASIBILITY_FAILED", ex.getCode());
        assertEquals("Failed", decision.getStatus());
        verify(decisionRepository).save(decision);
    }

    @Test
    @DisplayName("approveDecision fails if cargo is hazmat but truck lacks hazmat placarding")
    void approveDecision_revalidationFailsHazmat() {
        UUID decisionId = UUID.randomUUID();
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");
        decision.setLoadId(loadId);
        decision.setTruckId(truckId);

        Load load = new Load();
        load.setId(loadId);
        load.setIsHazmat(true);

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");
        truck.setIsHazmatPlacarded(false);

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decisionId, "Approve note", UUID.randomUUID(), tenantId));
        assertEquals("FEASIBILITY_FAILED", ex.getCode());
        assertEquals("Failed", decision.getStatus());
        verify(decisionRepository).save(decision);
    }

    @Test
    @DisplayName("approveDecision fails if load is already DELIVERED or CANCELLED")
    void approveDecision_revalidationFailsDeliveredLoad() {
        UUID decisionId = UUID.randomUUID();
        UUID loadId = UUID.randomUUID();
        UUID truckId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");
        decision.setLoadId(loadId);
        decision.setTruckId(truckId);

        Load load = new Load();
        load.setId(loadId);
        load.setStatus("DELIVERED");

        Truck truck = new Truck();
        truck.setId(truckId);
        truck.setStatus("AVAILABLE");

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(truckRepository.findById(truckId)).thenReturn(Optional.of(truck));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decisionId, "Approve note", UUID.randomUUID(), tenantId));
        assertEquals("FEASIBILITY_FAILED", ex.getCode());
        assertEquals("Failed", decision.getStatus());
        verify(decisionRepository).save(decision);
    }

    @Test
    @DisplayName("rejectDecision requires non-blank reason")
    void rejectDecision_requiresReason() {
        UUID decisionId = UUID.randomUUID();
        ApiException ex = assertThrows(
                ApiException.class, () -> service.rejectDecision(decisionId, "  ", UUID.randomUUID(), "tenant-1"));
        assertEquals("REJECTION_REASON_REQUIRED", ex.getCode());
    }

    @Test
    @DisplayName("approveDecision is blocked while the approval flag is off and never assigns a truck")
    void approveDecision_approvalDisabled_doesNotAssign() {
        rebindService(dispatchProperties(false));

        UUID decisionId = UUID.randomUUID();

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.approveDecision(decisionId, "Approve note", UUID.randomUUID(), "tenant-1"));
        assertEquals("AI_APPROVAL_DISABLED", ex.getCode());
        verify(decisionRepository, never()).findByIdAndTenantId(any(), any());
        verify(tripPlacement, never()).place(any(), any());
    }

    @Test
    @DisplayName("load status restores the latest evidence-unavailable run from the audit repository")
    void getLoadStatus_restoresEvidenceUnavailableRun() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";

        Load load = new Load();
        load.setId(loadId);
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapRepository.findByTenantIdAndLoadId(tenantId, loadId)).thenReturn(List.of());
        when(decisionRepository.findByLoadIdAndStatusAndTenantId(loadId, "Suggested", tenantId))
                .thenReturn(List.of());
        var latestRun = new AiRun();
        latestRun.setId(UUID.randomUUID());
        latestRun.setStatus("FALLBACK");
        latestRun.setPromptVersion("evidence_unavailable");
        latestRun.setResultSummary("Chưa thể tạo đề xuất điều phối vì thiếu dữ liệu đã xác thực.");
        latestRun.setCreatedAt(OffsetDateTime.parse("2026-11-04T10:00:00Z"));
        when(runRepository.searchRuns(eq(tenantId), eq(loadId), eq("DISPATCH_OPTIMIZATION"), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(latestRun)));

        var status = service.getLoadStatus(loadId, tenantId);

        assertEquals("UNASSIGNED", status.dispatchStatus());
        assertNull(status.latestSessionId());
        assertEquals(latestRun.getId(), status.latestRunId());
        assertEquals("FALLBACK", status.latestRunStatus());
        assertEquals("EVIDENCE_UNAVAILABLE", status.latestRunResultCode());
        assertEquals(latestRun.getResultSummary(), status.latestRunSummary());
        assertEquals(latestRun.getCreatedAt(), status.latestRunAt());
        verify(decisionRepository, never()).save(any(AiDispatchDecision.class));
    }

    @Test
    @DisplayName("a load on a trip without a truck still waits for one, whatever its status")
    void getLoadStatus_assignedWithoutTruckCanBeApproved() {
        String tenantId = "tenant-1";
        Load load = new Load();
        load.setId(UUID.randomUUID());
        load.setStatus("ASSIGNED");
        AiDispatchSession session = new AiDispatchSession();
        session.setId(UUID.randomUUID());
        AiDispatchDecision pending = new AiDispatchDecision();
        pending.setId(UUID.randomUUID());
        pending.setSession(session);
        when(loadRepository.findById(load.getId())).thenReturn(Optional.of(load));
        when(decisionRepository.findByLoadIdAndStatusAndTenantId(load.getId(), "Suggested", tenantId))
                .thenReturn(List.of(pending));
        when(runRepository.searchRuns(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));

        var status = service.getLoadStatus(load.getId(), tenantId);

        assertEquals("SUGGESTED", status.dispatchStatus());
        assertTrue(status.capabilities().canApprove());
    }

    @Test
    @DisplayName("BUG-06: a Groq-reranked decision keeps rank, score, confidence and metrics when read back")
    void groqRerankedDecision_isParsedWhenReadBack() {
        String tenantId = "tenant-1";
        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(UUID.randomUUID());
        decision.setTenantId(tenantId);
        decision.setLoadId(UUID.randomUUID());
        decision.setStatus("Suggested");
        decision.setTruckId(UUID.randomUUID());
        decision.setToolName("groq_dispatch_rerank_v1");
        decision.setToolOutput(
                "{\"rank\":2,\"score\":81.5,\"deadheadMiles\":12.5,\"hosRemainingHours\":7.5,\"confidence\":\"HIGH\"}");
        when(decisionRepository.findPageByTenantIdAndStatus(eq(tenantId), eq("Suggested"), any()))
                .thenReturn(new PageImpl<>(List.of(decision)));
        when(truckRepository.findAllWithMainDriverByIdIn(List.of(decision.getTruckId())))
                .thenReturn(List.of());

        var suggestion = service.getPendingDecisions(tenantId, PageRequest.of(0, 10))
                .getContent()
                .getFirst();

        assertEquals(2, suggestion.rank());
        assertEquals(0, new BigDecimal("81.5").compareTo(suggestion.score()));
        assertEquals("HIGH", suggestion.confidence());
        assertEquals(12.5, suggestion.metrics().deadheadMiles());
        assertEquals(7.5, suggestion.metrics().hosRemainingHours());
    }

    @Test
    @DisplayName("BUG-06: load status reports GROQ_RERANKED for a Groq run, like the run result does")
    void getLoadStatus_reportsGroqRerankedRun() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";
        Load load = new Load();
        load.setId(loadId);
        when(loadRepository.findById(loadId)).thenReturn(Optional.of(load));
        when(gapRepository.findByTenantIdAndLoadId(tenantId, loadId)).thenReturn(List.of());
        when(decisionRepository.findByLoadIdAndStatusAndTenantId(loadId, "Suggested", tenantId))
                .thenReturn(List.of());
        var latestRun = new AiRun();
        latestRun.setId(UUID.randomUUID());
        latestRun.setStatus("SUCCESS");
        latestRun.setPromptVersion("groq_llm_evidence_rerank_v1");
        when(runRepository.searchRuns(eq(tenantId), eq(loadId), eq("DISPATCH_OPTIMIZATION"), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(latestRun)));

        assertEquals("GROQ_RERANKED", service.getLoadStatus(loadId, tenantId).latestRunResultCode());
    }

    @Test
    @DisplayName("PERF-02: overview reads every load's status in a fixed set of bulk queries")
    void perf02_overviewUsesBulkQueries() {
        String tenantId = "tenant-1";
        UUID suggestedId = UUID.randomUUID(), assignedId = UUID.randomUUID(), unknownId = UUID.randomUUID();
        Load suggested = new Load();
        suggested.setId(suggestedId);
        suggested.setStatus("OPEN");
        Truck assignedTruck = new Truck();
        assignedTruck.setId(UUID.randomUUID());
        assignedTruck.setNumber("T-9");
        Load assigned = new Load();
        assigned.setId(assignedId);
        assigned.setStatus("ASSIGNED");
        assigned.setAssignedTruck(assignedTruck);
        AiDispatchSession session = new AiDispatchSession();
        session.setId(UUID.randomUUID());
        Truck suggestedTruck = new Truck();
        suggestedTruck.setId(UUID.randomUUID());
        suggestedTruck.setNumber("T-1");
        AiDispatchDecision pending = new AiDispatchDecision();
        pending.setId(UUID.randomUUID());
        pending.setLoadId(suggestedId);
        pending.setTruckId(suggestedTruck.getId());
        pending.setSession(session);
        AiLoadGap blocking = new AiLoadGap();
        blocking.setLoad(assigned);
        blocking.setStatus("OPEN");
        blocking.setSeverity("BLOCKING");
        AiRun run = new AiRun();
        run.setId(UUID.randomUUID());
        run.setLoadId(suggestedId);
        run.setStatus("SUCCESS");
        run.setPromptVersion("deterministic_evidence_v1");
        List<UUID> ids = List.of(suggestedId, unknownId, assignedId);
        when(loadRepository.findAllWithAssignedTruckByIdIn(ids)).thenReturn(List.of(assigned, suggested));
        when(gapRepository.findByTenantIdAndLoad_IdIn(tenantId, ids)).thenReturn(List.of(blocking));
        when(decisionRepository.findByLoadIdInAndStatusAndTenantId(ids, "Suggested", tenantId))
                .thenReturn(List.of(pending));
        when(runRepository.findLatestRunsForLoads(tenantId, ids, "DISPATCH_OPTIMIZATION"))
                .thenReturn(List.of(run));
        when(truckRepository.findAllById(Set.of(suggestedTruck.getId()))).thenReturn(List.of(suggestedTruck));

        var overview = service.getLoadsOverview(ids, tenantId);

        assertEquals(
                List.of(suggestedId, assignedId),
                overview.stream().map(AiDispatchDtos.LoadStatusView::loadId).toList());
        var first = overview.get(0);
        assertEquals("SUGGESTED", first.dispatchStatus());
        assertEquals("T-1", first.suggestedTruckNumber());
        assertEquals(pending.getId(), first.latestDecisionId());
        assertEquals("LLM_UNAVAILABLE", first.latestRunResultCode());
        var second = overview.get(1);
        assertEquals("EXECUTED", second.dispatchStatus());
        assertEquals("HAS_BLOCKING", second.gapStatus());
        assertEquals("T-9", second.suggestedTruckNumber());
        verify(loadRepository, never()).findById(any());
        verify(gapRepository, never()).findByTenantIdAndLoadId(any(), any());
        verify(decisionRepository, never()).findByLoadIdAndStatusAndTenantId(any(), any(), any());
        verify(runRepository, never()).searchRuns(any(), any(), any(), any(), any());
        verify(truckRepository, never()).findById(any());
    }

    @Test
    @DisplayName("PERF-01: routing and the LLM run with no transaction; reads and writes in short ones")
    void perf01_networkPhaseRunsOutsideTransactions() {
        UUID loadId = UUID.randomUUID();
        String tenantId = "tenant-1";
        Load load = new Load();
        load.setId(loadId);
        var transactions = new RecordingTransactionManager();
        var preparation = new DispatchEvidenceService.Preparation(List.of(), List.of(), true);
        service = service(fakeLlm, dispatchProperties, transactions);
        when(loadRepository.findById(loadId)).thenAnswer(call -> {
            assertTrue(transactions.active);
            return Optional.of(load);
        });
        when(dispatchEvidenceService.prepare(load)).thenAnswer(call -> {
            assertTrue(transactions.active);
            return preparation;
        });
        when(dispatchEvidenceService.evaluate(load, preparation, 5)).thenAnswer(call -> {
            assertFalse(transactions.active, "routing must not run inside a transaction");
            return new DispatchEvidenceService.Assessment(List.of(), List.of("Thiếu dữ liệu"));
        });
        when(sessionRepository.saveAndFlush(any(AiDispatchSession.class))).thenAnswer(call -> {
            assertTrue(transactions.active);
            AiDispatchSession saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        service.runDispatch(
                new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null), UUID.randomUUID(), tenantId);

        assertEquals(List.of("read-only", "read-write"), transactions.started);
        assertFalse(transactions.active);
    }

    /** Records each transaction it starts; the test asserts which calls happen inside one. */
    private static final class RecordingTransactionManager implements PlatformTransactionManager {
        final List<String> started = new ArrayList<>();
        boolean active;

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            started.add(definition != null && definition.isReadOnly() ? "read-only" : "read-write");
            active = true;
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
            active = false;
        }

        @Override
        public void rollback(TransactionStatus status) {
            active = false;
        }
    }

    @Test
    void resultCodeForCoversEveryRankingSource() {
        assertEquals("EVIDENCE_UNAVAILABLE", AiDispatchService.resultCodeFor("evidence_unavailable"));
        assertEquals("GROQ_RERANKED", AiDispatchService.resultCodeFor("groq_llm_evidence_rerank_v1"));
        assertEquals("LLM_UNAVAILABLE", AiDispatchService.resultCodeFor("deterministic_evidence_v1"));
        assertNull(AiDispatchService.resultCodeFor(null));
        assertNull(AiDispatchService.resultCodeFor("something_else"));
    }

    @Test
    @DisplayName("rejectDecision marks status as Rejected with reason")
    void rejectDecision_success() {
        UUID decisionId = UUID.randomUUID();
        String tenantId = "tenant-1";

        AiDispatchDecision decision = new AiDispatchDecision();
        decision.setId(decisionId);
        decision.setTenantId(tenantId);
        decision.setStatus("Suggested");

        when(decisionRepository.findByIdAndTenantId(decisionId, tenantId)).thenReturn(Optional.of(decision));
        when(decisionRepository.save(any(AiDispatchDecision.class))).thenAnswer(i -> i.getArgument(0));

        var suggestion = service.rejectDecision(decisionId, "Tài xế bận", UUID.randomUUID(), tenantId);

        assertEquals("Rejected", decision.getStatus());
        assertEquals("Tài xế bận", decision.getRejectionReason());
    }
}
