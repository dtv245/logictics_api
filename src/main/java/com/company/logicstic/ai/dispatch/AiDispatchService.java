package com.company.logicstic.ai.dispatch;

import com.company.logicstic.ai.config.AiDispatchProperties;
import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.dispatch.dto.AiDispatchDtos;
import com.company.logicstic.ai.dispatch.evidence.DispatchEvidenceService;
import com.company.logicstic.ai.gap.AiGapService;
import com.company.logicstic.ai.llm.LlmClient;
import com.company.logicstic.ai.llm.PromptBuilder;
import com.company.logicstic.entity.AiDispatchDecision;
import com.company.logicstic.entity.AiDispatchSession;
import com.company.logicstic.entity.AiLoadGap;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.FeasibilityFailedException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.AiDispatchDecisionRepository;
import com.company.logicstic.repository.AiDispatchSessionRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TruckRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@Service
@Slf4j
public class AiDispatchService {

    private final AiDispatchSessionRepository sessionRepository;
    private final AiDispatchDecisionRepository decisionRepository;
    private final LoadRepository loadRepository;
    private final TruckRepository truckRepository;
    private final EmployeeRepository employeeRepository;
    private final AiGapService gapService;
    private final LlmClient llmClient;
    private final PromptBuilder promptBuilder;
    private final AiProperties properties;
    private final AiDispatchProperties dispatchProperties;
    private final com.company.logicstic.service.load.LoadService loadService;
    private final com.company.logicstic.repository.AiLoadGapRepository gapRepository;
    private final com.company.logicstic.repository.AiRunRepository runRepository;
    private final DispatchEvidenceService dispatchEvidenceService;
    private final TripDriverAssignmentRepository assignmentRepository;
    /** The application's Spring-managed Jackson 3 mapper (a plain JsonMapper when built without Spring). */
    private final ObjectMapper json;
    /**
     * Short transactions around the database phases of a dispatch run. Null when built without Spring
     * (unit tests): the phases then run in the caller's context.
     */
    private final TransactionTemplate readTransaction;

    private final TransactionTemplate writeTransaction;

    public AiDispatchService(
            AiDispatchSessionRepository sessionRepository,
            AiDispatchDecisionRepository decisionRepository,
            LoadRepository loadRepository,
            TruckRepository truckRepository,
            EmployeeRepository employeeRepository,
            AiGapService gapService,
            LlmClient llmClient,
            PromptBuilder promptBuilder,
            AiProperties properties,
            AiDispatchProperties dispatchProperties,
            com.company.logicstic.service.load.LoadService loadService,
            com.company.logicstic.repository.AiLoadGapRepository gapRepository,
            com.company.logicstic.repository.AiRunRepository runRepository,
            DispatchEvidenceService dispatchEvidenceService) {
        this(
                sessionRepository,
                decisionRepository,
                loadRepository,
                truckRepository,
                employeeRepository,
                gapService,
                llmClient,
                promptBuilder,
                properties,
                dispatchProperties,
                loadService,
                gapRepository,
                runRepository,
                dispatchEvidenceService,
                null);
    }

    public AiDispatchService(
            AiDispatchSessionRepository sessionRepository,
            AiDispatchDecisionRepository decisionRepository,
            LoadRepository loadRepository,
            TruckRepository truckRepository,
            EmployeeRepository employeeRepository,
            AiGapService gapService,
            LlmClient llmClient,
            PromptBuilder promptBuilder,
            AiProperties properties,
            AiDispatchProperties dispatchProperties,
            com.company.logicstic.service.load.LoadService loadService,
            com.company.logicstic.repository.AiLoadGapRepository gapRepository,
            com.company.logicstic.repository.AiRunRepository runRepository,
            DispatchEvidenceService dispatchEvidenceService,
            TripDriverAssignmentRepository assignmentRepository) {
        this(
                sessionRepository,
                decisionRepository,
                loadRepository,
                truckRepository,
                employeeRepository,
                gapService,
                llmClient,
                promptBuilder,
                properties,
                dispatchProperties,
                loadService,
                gapRepository,
                runRepository,
                dispatchEvidenceService,
                assignmentRepository,
                JsonMapper.builder().build(),
                null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AiDispatchService(
            AiDispatchSessionRepository sessionRepository,
            AiDispatchDecisionRepository decisionRepository,
            LoadRepository loadRepository,
            TruckRepository truckRepository,
            EmployeeRepository employeeRepository,
            AiGapService gapService,
            LlmClient llmClient,
            PromptBuilder promptBuilder,
            AiProperties properties,
            AiDispatchProperties dispatchProperties,
            com.company.logicstic.service.load.LoadService loadService,
            com.company.logicstic.repository.AiLoadGapRepository gapRepository,
            com.company.logicstic.repository.AiRunRepository runRepository,
            DispatchEvidenceService dispatchEvidenceService,
            TripDriverAssignmentRepository assignmentRepository,
            ObjectMapper json,
            PlatformTransactionManager transactionManager) {
        this.json = json;
        if (transactionManager == null) {
            this.readTransaction = null;
            this.writeTransaction = null;
        } else {
            this.readTransaction = new TransactionTemplate(transactionManager);
            this.readTransaction.setReadOnly(true);
            this.writeTransaction = new TransactionTemplate(transactionManager);
        }
        this.sessionRepository = sessionRepository;
        this.decisionRepository = decisionRepository;
        this.loadRepository = loadRepository;
        this.truckRepository = truckRepository;
        this.employeeRepository = employeeRepository;
        this.gapService = gapService;
        this.llmClient = llmClient;
        this.promptBuilder = promptBuilder;
        this.properties = properties;
        this.dispatchProperties = dispatchProperties;
        this.loadService = loadService;
        this.gapRepository = gapRepository;
        this.runRepository = runRepository;
        this.dispatchEvidenceService = dispatchEvidenceService;
        this.assignmentRepository = assignmentRepository;
    }

    /**
     * Runs dispatch in three phases so no database connection is held while waiting on the network:
     * a short read-only transaction loads the load and its candidate data, routing and the LLM are
     * called with no transaction, and a short transaction writes the session, decisions and audit.
     */
    public AiDispatchDtos.RunResult runDispatch(AiDispatchDtos.RunRequest request, UUID actorId, String tenantId) {
        log.info("Running AI Dispatch for loadId={} mode={} tenantId={}", request.loadId(), request.mode(), tenantId);

        long startTime = System.currentTimeMillis();
        if (!properties.isDispatchEnabledFor(tenantId)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "AI_FEATURE_DISABLED",
                    "Phân hệ AI Dispatch chưa được kích hoạt cho tenant này.");
        }

        // 1. Guard autonomous mode
        if ("Autonomous".equalsIgnoreCase(request.mode())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "AUTONOMOUS_MODE_LOCKED",
                    "Chế độ Autonomous hiện đang bị khóa. Chỉ cho phép chế độ HumanInTheLoop.");
        }

        // 2. Phase 1 (read-only transaction): load existence, gap precondition and candidate data
        DispatchInput input = inTransaction(readTransaction, () -> {
            Load found = loadRepository
                    .findById(request.loadId())
                    .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + request.loadId()));
            if (gapService.hasBlockingGaps(request.loadId(), tenantId)) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "BLOCKED_BY_GAP",
                        "Không thể điều phối vì load còn thông tin chặn (BLOCKING) chưa giải quyết. Vui lòng giải quyết gap trước.");
            }
            return new DispatchInput(found, dispatchEvidenceService.prepare(found));
        });
        Load load = input.load();

        // Phase 2 (no transaction): routing and the optional LLM rerank
        OffsetDateTime startedAt = OffsetDateTime.now();
        DispatchEvidenceService.Assessment assessment =
                dispatchEvidenceService.evaluate(load, input.preparation(), request.maxSuggestions());
        List<DispatchEvidenceService.Candidate> evidenceCandidates = assessment.candidates();
        List<RankedCandidate> rankedCandidates = evidenceCandidates.stream()
                .map(candidate -> new RankedCandidate(candidate, 0, "DETERMINISTIC", candidate.reasoning()))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        String rankingSource = evidenceCandidates.isEmpty() ? "evidence_unavailable" : "deterministic_evidence_v1";
        int inputTokens = 0;
        int outputTokens = 0;
        boolean tokenUsageMeasured = false;
        String modelUsed = null;
        String summary = evidenceCandidates.isEmpty()
                ? "Chưa thể tạo đề xuất điều phối. " + String.join(" ", assessment.missingEvidence())
                : "Đã tạo " + evidenceCandidates.size()
                        + " đề xuất theo điểm xác định từ tuyến đường, ETA, HOS và đơn giá lương. "
                        + "LLM chưa được cấu hình; thứ tự này do công thức xác định tạo ra. "
                        + (assessment.missingEvidence().isEmpty()
                                ? ""
                                : "Thông tin còn thiếu: " + String.join(" ", assessment.missingEvidence()));

        if (!evidenceCandidates.isEmpty() && properties.llmRerankEnabled()) {
            try {
                String candidateData = buildGroqCandidateData(evidenceCandidates, request.instructions());
                LlmClient.Response llmResponse = llmClient.chat(new LlmClient.Request(
                        promptBuilder.buildDispatchReasoningSystemPrompt(),
                        candidateData,
                        List.of(),
                        0.2,
                        properties.maxTokens(),
                        properties.activeModel()));
                rankedCandidates = parseGroqRankings(evidenceCandidates, llmResponse.text());
                rankingSource = "groq_llm_evidence_rerank_v1";
                modelUsed = llmResponse.model();
                inputTokens = llmResponse.inputTokens();
                outputTokens = llmResponse.outputTokens();
                tokenUsageMeasured = !llmClient.reportsSyntheticUsage();
                JsonNode llmOutput = json.readTree(stripJsonFence(llmResponse.text()));
                String llmSummary = llmOutput.path("summary").asString("").trim();
                summary = llmSummary.isBlank()
                        ? "Groq đã xếp hạng lại các ứng viên vượt qua kiểm tra khả thi."
                        : llmSummary;
            } catch (Exception ex) {
                log.warn(
                        "Groq dispatch reranking failed; retaining deterministic evidence ranking for loadId={} (errorType={})",
                        request.loadId(),
                        ex.getClass().getSimpleName());
                summary = "Groq chưa thể xếp hạng lại; đang giữ thứ tự xác định từ dữ liệu vận hành. "
                        + (assessment.missingEvidence().isEmpty()
                                ? ""
                                : "Thông tin còn thiếu: " + String.join(" ", assessment.missingEvidence()));
            }
        }

        // Groq reports real tokens but its pricing is not configured here; do not invent a USD cost.
        BigDecimal estimatedCostUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        // Phase 3 (write transaction): session, decisions, evidence gap and audit
        final List<RankedCandidate> finalRanked = rankedCandidates;
        final String finalRankingSource = rankingSource;
        final int finalInputTokens = inputTokens;
        final int finalOutputTokens = outputTokens;
        final boolean finalTokenUsageMeasured = tokenUsageMeasured;
        final String finalModelUsed = modelUsed;
        final String finalSummary = summary;
        return inTransaction(
                writeTransaction,
                () -> persistRun(
                        request,
                        actorId,
                        tenantId,
                        load,
                        assessment,
                        startTime,
                        startedAt,
                        finalRanked,
                        finalRankingSource,
                        finalInputTokens,
                        finalOutputTokens,
                        finalTokenUsageMeasured,
                        finalModelUsed,
                        finalSummary,
                        estimatedCostUsd));
    }

    private AiDispatchDtos.RunResult persistRun(
            AiDispatchDtos.RunRequest request,
            UUID actorId,
            String tenantId,
            Load load,
            DispatchEvidenceService.Assessment assessment,
            long startTime,
            OffsetDateTime startedAt,
            List<RankedCandidate> rankedCandidates,
            String rankingSource,
            int inputTokens,
            int outputTokens,
            boolean tokenUsageMeasured,
            String modelUsed,
            String summary,
            BigDecimal estimatedCostUsd) {
        // 6. Persist AiDispatchSession
        AiDispatchSession session = new AiDispatchSession();
        session.setTenantId(tenantId);
        session.setMode("HumanInTheLoop");
        session.setStatus("COMPLETED");
        session.setTriggeredByUserId(actorId);
        session.setStartedAt(startedAt);
        session.setCompletedAt(OffsetDateTime.now());
        session.setInstructions(request.instructions());
        session.setInputTokensUsed(inputTokens);
        session.setOutputTokensUsed(outputTokens);
        session.setCacheReadTokens(0);
        session.setCacheCreationTokens(0);
        session.setEstimatedCostUsd(estimatedCostUsd);
        session.setModelUsed(modelUsed);
        session.setDecisionCount(rankedCandidates.size());
        session.setSummary(summary);
        session.setRequestCost(1);
        session.setIsOverage(false);

        // Flush so the IDENTITY-generated session number is read back for the run result.
        AiDispatchSession savedSession = sessionRepository.saveAndFlush(session);

        // Mark previously Suggested decisions for this load as Superseded
        List<AiDispatchDecision> oldSuggested =
                decisionRepository.findByLoadIdAndStatusAndTenantId(load.getId(), "Suggested", tenantId);
        for (AiDispatchDecision old : oldSuggested) {
            old.markSuperseded("Superseded by newer dispatch session " + savedSession.getId());
            decisionRepository.save(old);
        }

        Duration ttl =
                dispatchProperties.decisionTtl() != null ? dispatchProperties.decisionTtl() : Duration.ofHours(24);
        OffsetDateTime expiresAt = OffsetDateTime.now().plus(ttl);

        List<AiDispatchDtos.Suggestion> suggestions = new ArrayList<>();
        for (int i = 0; i < rankedCandidates.size(); i++) {
            RankedCandidate ranked = rankedCandidates.get(i);
            DispatchEvidenceService.Candidate candidate = ranked.candidate();
            int rank = i + 1;
            Truck truck = candidate.truck();
            AiDispatchDecision decision = new AiDispatchDecision();
            decision.setSession(savedSession);
            decision.setTenantId(tenantId);
            decision.setType("DISPATCH_RECOMMENDATION");
            decision.setStatus("Suggested");
            decision.setExpiresAt(expiresAt);
            decision.setReasoning(ranked.reasoning());
            decision.setToolName(
                    rankingSource.startsWith("groq_") ? "groq_dispatch_rerank_v1" : "deterministic_dispatch_v1");
            decision.setToolInput(candidate.evidenceJson());
            decision.setToolOutput(
                    "{\"rank\":" + rank + ",\"score\":" + candidate.score().toPlainString()
                            + ",\"deadheadMiles\":" + candidate.deadheadMiles()
                            + ",\"hosRemainingHours\":" + (candidate.drivingMinutesRemaining() / 60.0)
                            + ",\"confidence\":\"" + ranked.confidence() + "\"}");
            decision.setLoadId(load.getId());
            decision.setTruckId(truck.getId());
            AiDispatchDecision savedDecision = decisionRepository.save(decision);
            suggestions.add(new AiDispatchDtos.Suggestion(
                    savedDecision.getId(),
                    load.getId(),
                    rank,
                    truck.getId(),
                    truck.getNumber(),
                    truck.getMainDriver().getId(),
                    (truck.getMainDriver().getFirstName() + " "
                                    + truck.getMainDriver().getLastName())
                            .trim(),
                    candidate.score(),
                    ranked.confidence(),
                    ranked.reasoning(),
                    new AiDispatchDtos.SuggestionMetric(
                            candidate.deadheadMiles(), null, candidate.drivingMinutesRemaining() / 60.0, null),
                    "Suggested"));
        }
        persistEvidenceGap(load, tenantId, assessment.missingEvidence());

        long latencyMs = System.currentTimeMillis() - startTime;
        com.company.logicstic.entity.AiRun audit = new com.company.logicstic.entity.AiRun();
        audit.setTenantId(tenantId);
        audit.setRunType("DISPATCH_OPTIMIZATION");
        audit.setStatus("evidence_unavailable".equals(rankingSource) ? "FALLBACK" : "SUCCESS");
        audit.setLoadId(request.loadId());
        audit.setModelName(savedSession.getModelUsed());
        audit.setPromptVersion(rankingSource);
        audit.setInputTokens(inputTokens);
        audit.setOutputTokens(outputTokens);
        audit.setTotalTokens(inputTokens + outputTokens);
        audit.setEstimatedCostUsd(savedSession.getEstimatedCostUsd());
        audit.setLatencyMs(latencyMs);
        audit.setResultSummary(savedSession.getSummary());
        runRepository.save(audit);

        return new AiDispatchDtos.RunResult(
                savedSession.getId(),
                savedSession.getNumber(),
                savedSession.getStatus(),
                audit.getStatus(),
                resultCodeFor(rankingSource),
                savedSession.getMode(),
                rankingSource,
                savedSession.getModelUsed(),
                new AiDispatchDtos.TokenUsage(
                        inputTokens, outputTokens, inputTokens + outputTokens, tokenUsageMeasured),
                savedSession.getEstimatedCostUsd(),
                savedSession.getSummary(),
                List.copyOf(suggestions));
    }

    private record DispatchInput(Load load, DispatchEvidenceService.Preparation preparation) {}

    private static <T> T inTransaction(TransactionTemplate template, java.util.function.Supplier<T> work) {
        return template == null ? work.get() : template.execute(status -> work.get());
    }

    private record RankedCandidate(
            DispatchEvidenceService.Candidate candidate, int requestedRank, String confidence, String reasoning) {}

    private String buildGroqCandidateData(List<DispatchEvidenceService.Candidate> candidates, String instructions) {
        List<Map<String, Object>> safeCandidates = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            var candidate = candidates.get(i);
            safeCandidates.add(Map.of(
                    "candidate", i + 1,
                    "deadheadMiles", candidate.deadheadMiles(),
                    "totalRouteMiles", candidate.totalRouteMiles(),
                    "eta", candidate.eta().toString(),
                    "drivingMinutesRemaining", candidate.drivingMinutesRemaining(),
                    "estimatedDriverPay", candidate.driverPayEstimate(),
                    "currency", candidate.payCurrency(),
                    "evidenceSummary", candidate.reasoning()));
        }
        String wrappedInstructions = promptBuilder.sanitizeAndWrapUntrustedData(
                "dispatcher instructions",
                instructions == null ? "" : instructions.substring(0, Math.min(instructions.length(), 2000)));
        try {
            return "Return JSON only with summary and rankings[]. Each rank must reference a candidate number in the supplied list. "
                    + "Do not create IDs or candidates.\n" + wrappedInstructions
                    + "\nVERIFIED_CANDIDATES=" + json.writeValueAsString(safeCandidates);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Unable to serialize verified dispatch candidates", ex);
        }
    }

    private List<RankedCandidate> parseGroqRankings(List<DispatchEvidenceService.Candidate> candidates, String text) {
        try {
            JsonNode root = json.readTree(stripJsonFence(text));
            JsonNode rankings = root.path("rankings");
            if (!rankings.isArray() || rankings.isEmpty()) {
                throw new IllegalArgumentException("Groq response has no rankings");
            }
            List<RankedCandidate> result = new ArrayList<>();
            Set<Integer> used = new HashSet<>();
            for (JsonNode item : rankings) {
                int candidateNumber = item.path("rank").asInt(-1);
                if (candidateNumber < 1 || candidateNumber > candidates.size() || !used.add(candidateNumber)) continue;
                String confidence = item.path("confidence").asString("MEDIUM").toUpperCase(Locale.ROOT);
                if (!Set.of("HIGH", "MEDIUM", "LOW").contains(confidence)) confidence = "MEDIUM";
                String reasoning = item.path("reasoning").asString("").trim();
                if (reasoning.length() > 1000) reasoning = reasoning.substring(0, 1000);
                result.add(new RankedCandidate(
                        candidates.get(candidateNumber - 1),
                        candidateNumber,
                        confidence,
                        reasoning.isBlank()
                                ? candidates.get(candidateNumber - 1).reasoning()
                                : reasoning));
            }
            if (result.isEmpty()) throw new IllegalArgumentException("Groq returned no valid candidate ranks");
            for (int i = 0; i < candidates.size(); i++) {
                if (used.add(i + 1))
                    result.add(new RankedCandidate(
                            candidates.get(i),
                            i + 1,
                            "DETERMINISTIC",
                            candidates.get(i).reasoning()));
            }
            return List.copyOf(result);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Groq returned invalid JSON", ex);
        }
    }

    private static String stripJsonFence(String text) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed;
    }

    private void persistEvidenceGap(Load load, String tenantId, List<String> missing) {
        final String ruleCode = "DISPATCH_EVIDENCE_MISSING";
        var existing = gapRepository
                .findByTenantIdAndLoadIdAndRuleCode(tenantId, load.getId(), ruleCode)
                .orElse(null);
        if (missing == null || missing.isEmpty()) {
            if (existing != null && "OPEN".equals(existing.getStatus())) {
                existing.setStatus("RESOLVED");
                existing.setResolvedAt(OffsetDateTime.now());
                gapRepository.save(existing);
            }
            return;
        }
        String details = String.join(" ", missing);
        if (existing == null) {
            existing = new com.company.logicstic.entity.AiLoadGap();
            existing.setTenantId(tenantId);
            existing.setLoad(load);
            existing.setRuleCode(ruleCode);
            existing.setFieldName("dispatch_evidence");
            existing.setSeverity("WARNING");
            existing.setStatus("OPEN");
            existing.setAskCount(0);
            existing.setMaxAsks(properties.maxAsks());
            existing.setQuestionNatural(details);
            existing.setQuestionTemplate(details);
        } else {
            existing.setStatus("OPEN");
            existing.setResolvedAt(null);
            existing.setQuestionNatural(details);
            existing.setQuestionTemplate(details);
        }
        gapRepository.save(existing);
    }

    @Transactional(noRollbackFor = FeasibilityFailedException.class)
    public AiDispatchDtos.Suggestion approveDecision(UUID decisionId, String notes, UUID actorId, String tenantId) {
        if (!dispatchProperties.approvalEnabled()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_APPROVAL_DISABLED",
                    "Chức năng phê duyệt đề xuất AI đang tắt. Liên hệ quản trị viên để bật trước khi gán xe.");
        }

        // 1. Lock in fixed order: decision -> load -> truck
        AiDispatchDecision decision = decisionRepository
                .findByIdAndTenantIdForUpdate(decisionId, tenantId)
                .or(() -> decisionRepository.findByIdAndTenantId(decisionId, tenantId))
                .orElseThrow(() -> new ResourceNotFoundException("Decision not found: " + decisionId));

        // Idempotent double-click / retry: if already executed by this actor, return existing result cleanly
        if ("Executed".equalsIgnoreCase(decision.getStatus())
                && actorId != null
                && actorId.equals(decision.getApprovedByUserId())) {
            Truck existingTruck = decision.getTruckId() != null
                    ? truckRepository.findById(decision.getTruckId()).orElse(null)
                    : null;
            return toSuggestionView(decision, existingTruck);
        }

        // 2. Check decision status and TTL expiration
        if (!"Suggested".equalsIgnoreCase(decision.getStatus())) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.DECISION_NOT_PENDING.code(),
                    "Quyết định không ở trạng thái Suggested để phê duyệt.",
                    Map.of(
                            "currentStatus",
                            decision.getStatus() != null ? decision.getStatus() : "null",
                            "expectedStatus",
                            "Suggested"));
        }

        if (decision.getExpiresAt() != null && !OffsetDateTime.now().isBefore(decision.getExpiresAt())) {
            decision.markFailed("FEASIBILITY_FAILED: DECISION_EXPIRED: Đề xuất điều phối đã hết hạn (TTL)");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException("Đề xuất điều phối đã hết hạn (TTL). Vui lòng tạo đề xuất mới.");
        }

        // Lock load second
        Load load = loadRepository
                .findByIdForUpdate(decision.getLoadId())
                .or(() -> loadRepository.findById(decision.getLoadId()))
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + decision.getLoadId()));

        // Lock truck third
        Truck truck = truckRepository
                .findByIdForUpdate(decision.getTruckId())
                .or(() -> truckRepository.findById(decision.getTruckId()))
                .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + decision.getTruckId()));

        // 3. Revalidation (Must occur before ANY state mutation)
        if (load.getStatus() != null
                && Set.of("DELIVERED", "CANCELLED", "COMPLETED")
                        .contains(load.getStatus().toUpperCase(Locale.ROOT))) {
            decision.markFailed("FEASIBILITY_FAILED: Chuyến hàng ở trạng thái không thể gán xe: " + load.getStatus());
            decisionRepository.save(decision);
            throw new FeasibilityFailedException("Revalidation thất bại: Chuyến hàng đã kết thúc hoặc bị hủy.");
        }

        if (load.getAssignedTruck() != null) {
            decision.markFailed("FEASIBILITY_FAILED: Load đã được gán cho xe khác");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException("Revalidation thất bại: Chuyến hàng đã được gán xe trước đó.");
        }

        if ("MAINTENANCE".equalsIgnoreCase(truck.getStatus())) {
            decision.markFailed("FEASIBILITY_FAILED: Xe đang trong lịch bảo trì");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException("Revalidation thất bại: Xe đang trong lịch bảo trì.");
        }

        if ("OUT_OF_SERVICE".equalsIgnoreCase(truck.getStatus())) {
            decision.markFailed("FEASIBILITY_FAILED: Xe đang ngừng hoạt động (OUT_OF_SERVICE)");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException("Revalidation thất bại: Xe đang ngừng hoạt động.");
        }

        if (load.getWeightLbs() != null
                && truck.getVehicleCapacity() != null
                && load.getWeightLbs() > truck.getVehicleCapacity()) {
            decision.markFailed("FEASIBILITY_FAILED: Khối lượng hàng (" + load.getWeightLbs()
                    + " lbs) vượt tải trọng xe (" + truck.getVehicleCapacity() + " lbs)");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException(
                    "Revalidation thất bại: Tải trọng hàng vượt quá tải trọng xe cho phép.");
        }

        if (Boolean.TRUE.equals(load.getIsHazmat()) && !Boolean.TRUE.equals(truck.getIsHazmatPlacarded())) {
            decision.markFailed("FEASIBILITY_FAILED: Hàng nguy hiểm (Hazmat) yêu cầu xe có chứng nhận biển báo Hazmat");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException(
                    "Revalidation thất bại: Xe không đáp ứng tiêu chuẩn chở hàng nguy hiểm (Hazmat).");
        }

        // Shared feasibility and HOS check
        if (dispatchEvidenceService != null) {
            DispatchEvidenceService.FeasibilityResult feasibility =
                    dispatchEvidenceService.assessCandidateFeasibility(load, truck);
            if (feasibility != null && !feasibility.ok()) {
                decision.markFailed("FEASIBILITY_FAILED: " + feasibility.reason());
                decisionRepository.save(decision);
                throw new FeasibilityFailedException("Revalidation thất bại: " + feasibility.reason());
            }
        }

        // Check truck concurrency: truck already assigned to another active load
        if (loadRepository != null && loadRepository.existsActiveLoadForTruck(truck.getId(), load.getId())) {
            decision.markFailed("FEASIBILITY_FAILED: Xe đã được gán cho một chuyến hàng đang hoạt động khác");
            decisionRepository.save(decision);
            throw new FeasibilityFailedException(
                    "Revalidation thất bại: Xe đang chạy một chuyến hàng khác chưa hoàn thành.");
        }

        // Check driver overlapping schedule on trips
        if (truck.getMainDriver() != null && assignmentRepository != null) {
            OffsetDateTime windowFrom =
                    load.getRequestedPickupDate() != null ? load.getRequestedPickupDate() : OffsetDateTime.now();
            OffsetDateTime windowTo = load.getRequestedDeliveryDate();
            if (assignmentRepository.hasOverlappingAssignment(
                    truck.getMainDriver().getId(), windowFrom, windowTo)) {
                decision.markFailed(
                        "FEASIBILITY_FAILED: Tài xế đã có lịch phân công trên hành trình khác trong khoảng thời gian này");
                decisionRepository.save(decision);
                throw new FeasibilityFailedException(
                        "Revalidation thất bại: Tài xế bị trùng lịch trình phân công khác.");
            }
        }

        // 4. Execute Assignment via official domain LoadService (no shortcuts)
        loadService.assignTruck(load.getId(), truck.getId());

        decision.markExecuted(actorId, OffsetDateTime.now());
        AiDispatchDecision saved = decisionRepository.save(decision);

        return toSuggestionView(saved, truck);
    }

    @Transactional
    public AiDispatchDtos.Suggestion rejectDecision(UUID decisionId, String reason, UUID actorId, String tenantId) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "REJECTION_REASON_REQUIRED",
                    "Bắt buộc phải cung cấp lý do từ chối gợi ý điều phối.");
        }

        AiDispatchDecision decision = decisionRepository
                .findByIdAndTenantIdForUpdate(decisionId, tenantId)
                .or(() -> decisionRepository.findByIdAndTenantId(decisionId, tenantId))
                .orElseThrow(() -> new ResourceNotFoundException("Decision not found: " + decisionId));

        if (!"Suggested".equalsIgnoreCase(decision.getStatus())) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    com.company.logicstic.exception.ErrorCode.DECISION_NOT_PENDING.code(),
                    "Quyết định không ở trạng thái Suggested để từ chối.",
                    Map.of(
                            "currentStatus",
                            decision.getStatus() != null ? decision.getStatus() : "null",
                            "expectedStatus",
                            "Suggested"));
        }

        decision.setStatus("Rejected");
        decision.setRejectionReason(reason);
        decision.setApprovedByUserId(actorId);
        AiDispatchDecision saved = decisionRepository.save(decision);

        Truck truck = decision.getTruckId() != null
                ? truckRepository.findById(decision.getTruckId()).orElse(null)
                : null;
        return toSuggestionView(saved, truck);
    }

    @Transactional
    public void cancelSession(UUID sessionId, UUID actorId, String tenantId) {
        AiDispatchSession session = sessionRepository
                .findByIdAndTenantId(sessionId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionId));

        session.setStatus("CANCELLED");
        session.setCompletedAt(OffsetDateTime.now());
        sessionRepository.save(session);

        List<AiDispatchDecision> pending = decisionRepository.findBySessionIdAndStatus(sessionId, "Suggested");
        for (AiDispatchDecision d : pending) {
            d.setStatus("Rejected");
            d.setRejectionReason("Session cancelled by user");
            decisionRepository.save(d);
        }
    }

    @Transactional(readOnly = true)
    public Page<AiDispatchSession> getSessions(Pageable pageable, String status, String tenantId) {
        if (status != null && !status.isBlank()) {
            return sessionRepository.findByTenantIdAndStatus(tenantId, status, pageable);
        }
        return sessionRepository.findByTenantId(tenantId, pageable);
    }

    @Transactional(readOnly = true)
    public AiDispatchDtos.SessionDetail getSessionDetail(UUID sessionId, String tenantId, Pageable pageable) {
        AiDispatchSession session = sessionRepository
                .findByIdAndTenantId(sessionId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionId));

        Page<AiDispatchDecision> decisions = decisionRepository.findPageBySessionId(sessionId, pageable);
        List<UUID> truckIds = decisions.getContent().stream()
                .map(AiDispatchDecision::getTruckId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, Truck> trucks = truckIds.isEmpty()
                ? Map.of()
                : truckRepository.findAllWithMainDriverByIdIn(truckIds).stream()
                        .collect(java.util.stream.Collectors.toMap(Truck::getId, t -> t));
        List<AiDispatchDtos.Suggestion> suggestions = decisions
                .map(d -> toSuggestionView(d, trucks.get(d.getTruckId())))
                .getContent();

        return new AiDispatchDtos.SessionDetail(
                session.getId(),
                session.getNumber(),
                session.getMode(),
                session.getStatus(),
                session.getTriggeredByUserId(),
                session.getStartedAt(),
                session.getCompletedAt(),
                session.getModelUsed(),
                session.getDecisionCount(),
                session.getEstimatedCostUsd(),
                session.getSummary(),
                session.getErrorMessage(),
                suggestions,
                com.company.logicstic.dto.PageInfo.of(decisions));
    }

    @Transactional(readOnly = true)
    public AiDispatchDtos.SessionDetail getSessionDetail(UUID sessionId, String tenantId) {
        Pageable firstPage = org.springframework.data.domain.PageRequest.of(
                0,
                100,
                org.springframework.data.domain.Sort.by("createdAt")
                        .descending()
                        .and(org.springframework.data.domain.Sort.by("id").descending()));
        return getSessionDetail(sessionId, tenantId, firstPage);
    }

    @Transactional(readOnly = true)
    public Page<AiDispatchDtos.Suggestion> getPendingDecisions(String tenantId, Pageable pageable) {
        Page<AiDispatchDecision> pending =
                decisionRepository.findPageByTenantIdAndStatus(tenantId, "Suggested", pageable);
        List<UUID> truckIds = pending.getContent().stream()
                .map(AiDispatchDecision::getTruckId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, Truck> trucks = truckIds.isEmpty()
                ? Map.of()
                : truckRepository.findAllWithMainDriverByIdIn(truckIds).stream()
                        .collect(java.util.stream.Collectors.toMap(Truck::getId, t -> t));
        return pending.map(d -> toSuggestionView(d, trucks.get(d.getTruckId())));
    }

    @Transactional(readOnly = true)
    public AiDispatchDtos.LoadStatusView getLoadStatus(UUID loadId, String tenantId) {
        Load load = loadRepository
                .findById(loadId)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));

        var gaps = gapRepository.findByTenantIdAndLoadId(tenantId, loadId);
        var pendingDecisions = decisionRepository.findByLoadIdAndStatusAndTenantId(loadId, "Suggested", tenantId);
        AiDispatchDecision pendingDecision = pendingDecisions.isEmpty() ? null : pendingDecisions.getFirst();
        Page<com.company.logicstic.entity.AiRun> recentRuns = runRepository.searchRuns(
                tenantId, loadId, "DISPATCH_OPTIMIZATION", null, org.springframework.data.domain.PageRequest.of(0, 1));
        com.company.logicstic.entity.AiRun latestRun = recentRuns == null || recentRuns.isEmpty()
                ? null
                : recentRuns.getContent().getFirst();
        String pendingTruckNumber = pendingDecision == null
                ? null
                : truckRepository
                        .findById(pendingDecision.getTruckId())
                        .map(Truck::getNumber)
                        .orElse(null);
        return toLoadStatus(load, gaps, pendingDecision, pendingTruckNumber, latestRun);
    }

    /**
     * Status of up to 100 loads in a fixed number of queries (loads, gaps, pending decisions, latest
     * runs, truck numbers) instead of four to five queries per load. Unknown ids are skipped.
     */
    @Transactional(readOnly = true)
    public List<AiDispatchDtos.LoadStatusView> getLoadsOverview(List<UUID> loadIds, String tenantId) {
        if (loadIds == null || loadIds.isEmpty()) return List.of();
        if (loadIds.size() > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "OVERVIEW_LIMIT_EXCEEDED",
                    "Tối đa 100 loadIds cho mỗi lần truy vấn overview.");
        }
        List<UUID> ids = loadIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return List.of();

        Map<UUID, Load> loads = new HashMap<>();
        for (Load load : loadRepository.findAllWithAssignedTruckByIdIn(ids)) loads.put(load.getId(), load);

        Map<UUID, List<AiLoadGap>> gapsByLoad = new HashMap<>();
        for (AiLoadGap gap : gapRepository.findByTenantIdAndLoad_IdIn(tenantId, ids)) {
            gapsByLoad
                    .computeIfAbsent(gap.getLoad().getId(), id -> new ArrayList<>())
                    .add(gap);
        }
        Map<UUID, AiDispatchDecision> pendingByLoad = new HashMap<>();
        for (AiDispatchDecision decision :
                decisionRepository.findByLoadIdInAndStatusAndTenantId(ids, "Suggested", tenantId)) {
            pendingByLoad.putIfAbsent(decision.getLoadId(), decision);
        }
        Map<UUID, com.company.logicstic.entity.AiRun> latestRunByLoad = new HashMap<>();
        for (var run : runRepository.findLatestRunsForLoads(tenantId, ids, "DISPATCH_OPTIMIZATION")) {
            latestRunByLoad.putIfAbsent(run.getLoadId(), run);
        }
        Set<UUID> pendingTruckIds = new HashSet<>();
        pendingByLoad.values().forEach(d -> {
            if (d.getTruckId() != null) pendingTruckIds.add(d.getTruckId());
        });
        Map<UUID, String> truckNumbers = new HashMap<>();
        if (!pendingTruckIds.isEmpty()) {
            for (Truck truck : truckRepository.findAllById(pendingTruckIds))
                truckNumbers.put(truck.getId(), truck.getNumber());
        }

        List<AiDispatchDtos.LoadStatusView> result = new ArrayList<>();
        for (UUID id : loadIds) {
            Load load = id == null ? null : loads.get(id);
            if (load == null) continue;
            AiDispatchDecision pending = pendingByLoad.get(id);
            result.add(toLoadStatus(
                    load,
                    gapsByLoad.getOrDefault(id, List.of()),
                    pending,
                    pending == null ? null : truckNumbers.get(pending.getTruckId()),
                    latestRunByLoad.get(id)));
        }
        return List.copyOf(result);
    }

    private AiDispatchDtos.LoadStatusView toLoadStatus(
            Load load,
            List<AiLoadGap> gaps,
            AiDispatchDecision pendingDecision,
            String pendingTruckNumber,
            com.company.logicstic.entity.AiRun latestRun) {
        long blockingCount = gaps.stream()
                .filter(g -> "OPEN".equals(g.getStatus()) && "BLOCKING".equals(g.getSeverity()))
                .count();
        long warningCount = gaps.stream()
                .filter(g -> "OPEN".equals(g.getStatus()) && "WARNING".equals(g.getSeverity()))
                .count();

        String gapStatus = blockingCount > 0 ? "HAS_BLOCKING" : (warningCount > 0 ? "HAS_WARNING" : "CLEAN");

        String dispatchStatus = "UNASSIGNED";
        if (load.getAssignedTruck() != null || "ASSIGNED".equalsIgnoreCase(load.getStatus())) {
            dispatchStatus = "EXECUTED";
        } else if (pendingDecision != null) {
            dispatchStatus = "SUGGESTED";
        }

        boolean canApprove = pendingDecision != null && !"EXECUTED".equals(dispatchStatus);
        boolean canReject = pendingDecision != null;
        boolean canRerun = blockingCount == 0;
        boolean canViewRuns = true;

        UUID truckId = null;
        String truckNumber = null;
        if (pendingDecision != null) {
            truckId = pendingDecision.getTruckId();
            truckNumber = pendingTruckNumber;
        } else if (load.getAssignedTruck() != null) {
            truckId = load.getAssignedTruck().getId();
            truckNumber = load.getAssignedTruck().getNumber();
        }

        return new AiDispatchDtos.LoadStatusView(
                load.getId(),
                gapStatus,
                (int) blockingCount,
                (int) warningCount,
                dispatchStatus,
                pendingDecision != null ? pendingDecision.getSession().getId() : null,
                pendingDecision != null ? pendingDecision.getId() : null,
                truckId,
                truckNumber,
                new AiDispatchDtos.LoadCapabilities(canApprove, canReject, canRerun, canViewRuns),
                latestRun != null ? latestRun.getId() : null,
                latestRun != null ? latestRun.getStatus() : null,
                latestRun != null ? resultCodeFor(latestRun.getPromptVersion()) : null,
                latestRun != null ? latestRun.getResultSummary() : null,
                latestRun != null ? latestRun.getCreatedAt() : null);
    }

    /**
     * Not transactional on purpose: the gap evaluation runs in its own transaction (AiGapService) and
     * runDispatch manages short transactions around its database phases, so neither waits on the
     * network while holding a connection.
     */
    public AiDispatchDtos.RerunResult rerun(UUID loadId, String target, UUID actorId, String tenantId) {
        String mode = (target == null || target.isBlank()) ? "both" : target.toLowerCase();
        Object gapResult = null;
        AiDispatchDtos.RunResult dispatchResult = null;

        if ("gap".equals(mode) || "both".equals(mode)) {
            gapResult = gapService.evaluateLoad(loadId, tenantId);
        }
        if ("dispatch".equals(mode) || "both".equals(mode)) {
            dispatchResult =
                    runDispatch(new AiDispatchDtos.RunRequest(loadId, "HumanInTheLoop", 5, null), actorId, tenantId);
        }
        return new AiDispatchDtos.RerunResult(loadId, mode, gapResult, dispatchResult);
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<AiDispatchDtos.RunAuditView> getRuns(
            UUID loadId,
            String type,
            String status,
            org.springframework.data.domain.Pageable pageable,
            String tenantId) {
        return runRepository
                .searchRuns(tenantId, loadId, type, status, pageable)
                .map(r -> new AiDispatchDtos.RunAuditView(
                        r.getId(),
                        r.getRunType(),
                        r.getStatus(),
                        r.getLoadId(),
                        r.getModelName(),
                        r.getPromptVersion(),
                        r.getInputTokens(),
                        r.getOutputTokens(),
                        r.getTotalTokens(),
                        r.getEstimatedCostUsd(),
                        r.getLatencyMs(),
                        r.getErrorMessage(),
                        r.getResultSummary(),
                        r.getCreatedAt()));
    }

    /** Both ranking paths store the same {rank, score, deadheadMiles, hosRemainingHours, confidence} output. */
    private static final java.util.Set<String> RANKED_TOOL_NAMES =
            java.util.Set.of("deterministic_dispatch_v1", "groq_dispatch_rerank_v1");

    /** One mapping from a run's ranking source (stored as the run's prompt version) to its result code. */
    static String resultCodeFor(String rankingSource) {
        if (rankingSource == null) return null;
        String source = rankingSource.toLowerCase(java.util.Locale.ROOT);
        if ("evidence_unavailable".equals(source)) return "EVIDENCE_UNAVAILABLE";
        if (source.startsWith("groq_")) return "GROQ_RERANKED";
        if ("deterministic_evidence_v1".equals(source)) return "LLM_UNAVAILABLE";
        return null;
    }

    private AiDispatchDtos.Suggestion toSuggestionView(AiDispatchDecision d, Truck truck) {
        String truckNum = truck != null ? truck.getNumber() : "";
        UUID driverId = (truck != null && truck.getMainDriver() != null)
                ? truck.getMainDriver().getId()
                : null;
        String driverName = (truck != null && truck.getMainDriver() != null)
                ? (truck.getMainDriver().getFirstName() + " "
                        + truck.getMainDriver().getLastName())
                : "";

        // Set.of(...).contains(null) throws, and legacy decisions have no tool name.
        if (d.getToolName() != null && RANKED_TOOL_NAMES.contains(d.getToolName()) && d.getToolOutput() != null) {
            try {
                var output = json.readTree(d.getToolOutput());
                return new AiDispatchDtos.Suggestion(
                        d.getId(),
                        d.getLoadId(),
                        output.path("rank").isNumber() ? output.path("rank").asInt() : null,
                        d.getTruckId(),
                        truckNum,
                        driverId,
                        driverName,
                        output.path("score").isNumber() ? output.path("score").decimalValue() : null,
                        output.path("confidence").asString("DETERMINISTIC"),
                        d.getReasoning(),
                        new AiDispatchDtos.SuggestionMetric(
                                output.path("deadheadMiles").isNumber()
                                        ? output.path("deadheadMiles").asDouble()
                                        : null,
                                null,
                                output.path("hosRemainingHours").isNumber()
                                        ? output.path("hosRemainingHours").asDouble()
                                        : null,
                                null),
                        d.getStatus());
            } catch (JacksonException e) {
                log.warn(
                        "Unable to read stored dispatch ranking output for decisionId={} toolName={}",
                        d.getId(),
                        d.getToolName());
            }
        }

        return new AiDispatchDtos.Suggestion(
                d.getId(),
                d.getLoadId(),
                null,
                d.getTruckId(),
                truckNum,
                driverId,
                driverName,
                null,
                null,
                d.getReasoning() != null
                        ? d.getReasoning()
                        : "Đề xuất phiên bản cũ chưa lưu snapshot bằng chứng tuyến đường, HOS, ETA hoặc chi phí.",
                new AiDispatchDtos.SuggestionMetric(null, null, null, null),
                d.getStatus());
    }
}
