package com.company.logicstic.service.payroll;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.domain.payroll.SettlementActions;
import com.company.logicstic.dto.payroll.DriverSettlementView;
import com.company.logicstic.dto.payroll.SettlementAdjustmentRequest;
import com.company.logicstic.dto.payroll.SettlementLineView;
import com.company.logicstic.entity.CalculationSnapshot;
import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.DriverSettlement;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.PayPeriod;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.DriverSettlementRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.PayPeriodRepository;
import com.company.logicstic.repository.SettlementLineRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.service.calculation.CalculationSnapshotService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Settles the pay of a driver for a period: the original settlement, its way to the
 * lock, and the adjustments and reversals that correct it afterwards.
 */
@Service
@RequiredArgsConstructor
public class DriverPayEngine {
    private final DriverPayLineCalculator lineCalculator;
    private final SettlementLineFactory lineFactory;
    private final SettlementCostProjector costProjector;
    private final SettlementRevenueGuard revenueGuard;
    private final SettlementReconciliationService settlementReconciliation;
    private final FinancialRoundingPolicy rounding;
    private final EmployeeRepository employeeRepository;
    private final PayPeriodRepository periodRepository;
    private final DriverSettlementRepository settlementRepository;
    private final SettlementLineRepository lineRepository;
    private final CalculationSnapshotService snapshotService;
    private final LoadRepository loadRepository;
    private final TripRepository tripRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Transactional
    public DriverSettlementView calculate(UUID driverId, UUID payPeriodId) {
        PayPeriod period = periodRepository
                .findByIdForUpdate(payPeriodId)
                .orElseThrow(() -> new BadRequestException("Pay period not found"));
        Employee driver = employeeRepository
                .findByIdForUpdate(driverId)
                .orElseThrow(() -> new BadRequestException("Driver not found"));
        Optional<DriverSettlement> prior =
                settlementRepository.findByDriverIdAndPayPeriodIdAndSettlementType(driverId, payPeriodId, "ORIGINAL");
        if (prior.isPresent()) {
            return view(prior.get()); // idempotent retry for original settlement creation
        }
        if (!"OPEN".equalsIgnoreCase(period.getStatus())) {
            throw new BadRequestException("Pay period is not open");
        }
        List<SettlementLine> previouslySettled = lineRepository.findOriginalLinesByDriver(driverId);
        DriverPay pay = lineCalculator.calculate(driverId, period);
        preventSourceReuse(pay.lines, previouslySettled);

        DriverSettlement settlement =
                newSettlement(driver, period, pay.headerPolicy, pay.headerPolicy.getPolicyVersion(), pay.currency);
        enterTotals(settlement, pay.lines);
        settlement.setMileagePay(money(pay.mileagePay(), pay.currency));
        settlement.setLoadPay(money(pay.loadPay(), pay.currency));
        settlement.setPercentagePay(money(pay.percentagePay(), pay.currency));
        settlement.setHourlyPay(money(pay.hourlyPay(), pay.currency));
        settlement.setAccessorialPay(money(pay.accessorialPay(), pay.currency));
        settlement.setEligibleMiles(pay.eligibleMiles());
        settlement.setEligibleHours(pay.eligibleHours());
        return save(
                settlement,
                pay.lines,
                "DRIVER_PAY",
                pay.snapshotInput(rounding.version()),
                pay.snapshotResult(settlement.getGrossEarnings(), settlement.getSettlementNet()));
    }

    @Transactional
    public DriverSettlementView transition(UUID id, String target, UUID actor) {
        if (actor == null || !employeeRepository.existsById(actor)) {
            throw new BadRequestException("SETTLEMENT_ACTOR_REQUIRED", "Persisted approval/lock actor required");
        }
        if (Set.of("APPROVED", "LOCKED").contains(target)) {
            revenueGuard.lockSources(id);
        }
        DriverSettlement s = settlementRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new BadRequestException("Settlement not found"));
        String state = s.getStatus();
        if (target.equals(state)) {
            return view(s); // retry-safe command response
        }
        if (Set.of("APPROVED", "LOCKED").contains(target)) {
            revenueGuard.requireFresh(s, lineRepository.findBySettlementIdOrderById(id));
        }
        settlementReconciliation.reconcile(s, lineRepository.findBySettlementIdOrderById(id));
        if ("CALCULATED".equals(target) && "VALIDATION_REQUIRED".equals(state)) {
            s.setStatus(target);
            s.setValidationReason(null);
        } else if ("IN_REVIEW".equals(target) && "CALCULATED".equals(state)) {
            s.setStatus(target);
            s.setReviewedAt(now());
            s.setReviewedBy(actor);
        } else if ("APPROVED".equals(target) && "IN_REVIEW".equals(state)) {
            s.setStatus(target);
            s.setApprovedAt(now());
            s.setApprovedBy(actor);
        } else if ("LOCKED".equals(target) && "APPROVED".equals(state)) {
            s.setLockedAt(now());
            s.setLockedBy(actor);
            costProjector.project(s);
            s.setStatus(target);
        } else {
            throw new BadRequestException(
                    "INVALID_SETTLEMENT_TRANSITION", "Cannot transition settlement from " + state + " to " + target);
        }
        return view(settlementRepository.save(s));
    }

    @Transactional
    public DriverSettlementView requireValidation(UUID id, String reason, UUID actor) {
        if (actor == null
                || !employeeRepository.existsById(actor)
                || reason == null
                || reason.isBlank()
                || reason.length() > 1000) {
            throw new BadRequestException(
                    "SETTLEMENT_VALIDATION_INPUT_REQUIRED", "Persisted actor and validation reason required");
        }
        var s = settlementRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new BadRequestException("Settlement not found"));
        if (!SettlementActions.OPEN_STATUSES.contains(s.getStatus())) {
            throw new BadRequestException(
                    "INVALID_SETTLEMENT_TRANSITION", "Finalized settlements cannot be reopened for validation");
        }
        s.setStatus("VALIDATION_REQUIRED");
        s.setValidationReason(reason);
        s.setReviewedAt(null);
        s.setReviewedBy(null);
        s.setApprovedAt(null);
        s.setApprovedBy(null);
        return view(settlementRepository.save(s));
    }

    @Transactional(readOnly = true)
    public Page<DriverSettlementView> list(
            UUID payPeriodId, UUID driverId, String status, String settlementType, Pageable pageable) {
        return settlementRepository
                .findSettlementPage(payPeriodId, driverId, status, settlementType, pageable)
                .map(s -> DriverSettlementView.from(s, List.of()));
    }

    @Transactional(readOnly = true)
    public DriverSettlementView get(UUID id) {
        DriverSettlement settlement =
                settlementRepository.findById(id).orElseThrow(() -> new BadRequestException("Settlement not found"));
        return view(settlement);
    }

    @Transactional
    public DriverSettlementView createAdjustment(UUID parentId, SettlementAdjustmentRequest request) {
        requireValid(request);
        DriverSettlement parent = finalizedParent(parentId);
        var prior = settlementRepository.findByParentSettlementIdAndRequestKey(parentId, request.idempotencyKey());
        if (prior.isPresent()) {
            requireSameRequest(prior.get(), request);
            return view(prior.get());
        }
        List<SettlementLine> lines = new ArrayList<>();
        for (SettlementAdjustmentRequest.Line item : request.lines()) {
            lines.add(adjustmentLine(item, parent.getCurrency()));
        }
        return createChild(parent, "ADJUSTMENT", request.reason(), lines, request);
    }

    private static void requireValid(SettlementAdjustmentRequest request) {
        if (request == null
                || request.idempotencyKey() == null
                || request.idempotencyKey().isBlank()
                || request.idempotencyKey().length() > 120
                || request.reason() == null
                || request.reason().isBlank()
                || request.reason().length() > 300
                || request.lines() == null
                || request.lines().isEmpty()) {
            throw new BadRequestException(
                    "ADJUSTMENT_INPUT_REQUIRED", "Idempotency key, reason and explicit lines required");
        }
        if (request.lines().stream().anyMatch(Objects::isNull)) {
            throw new BadRequestException("ADJUSTMENT_LINE_INVALID", "Adjustment lines must not contain null entries");
        }
    }

    private static void requireValid(SettlementAdjustmentRequest.Line item) {
        if (item.amount() == null
                || item.amount().signum() <= 0
                || item.lineClass() == null
                || !Set.of("EARNING", "DEDUCTION", "REIMBURSEMENT").contains(item.lineClass())
                || item.lineType() == null
                || item.lineType().isBlank()
                || item.lineType().length() > 50
                || item.description() == null
                || item.description().isBlank()
                || item.description().length() > 300) {
            throw new BadRequestException(
                    "ADJUSTMENT_LINE_INVALID", "Explicit valid line class/type/description/positive amount required");
        }
    }

    private void requireSameRequest(DriverSettlement adjustment, SettlementAdjustmentRequest request) {
        if (!objectMapper
                .readTree(adjustment.getCalculationSnapshot().getInputJson())
                .get("request")
                .equals(objectMapper.readTree(json(request)))) {
            throw new BadRequestException(
                    "ADJUSTMENT_IDEMPOTENCY_CONFLICT", "Idempotency key already has different financial inputs");
        }
    }

    private SettlementLine adjustmentLine(SettlementAdjustmentRequest.Line item, String currency) {
        requireValid(item);
        Load load = item.loadId() == null
                ? null
                : loadRepository
                        .findById(item.loadId())
                        .orElseThrow(() -> new BadRequestException("Adjustment load not found"));
        Trip trip = item.tripId() == null
                ? null
                : tripRepository
                        .findById(item.tripId())
                        .orElseThrow(() -> new BadRequestException("Adjustment trip not found"));
        boolean isDriverCost = "EARNING".equals(item.lineClass())
                || ("DEDUCTION".equals(item.lineClass()) && "DRIVER_COST_CORRECTION".equals(item.lineType()));
        return lineFactory.line(
                item.lineType().trim().toUpperCase(Locale.ROOT),
                item.lineClass(),
                trip,
                trip == null ? load : loadOnTrip(trip, load),
                item.description(),
                BigDecimal.ONE,
                "ADJUSTMENT",
                item.amount(),
                item.amount(),
                currency,
                isDriverCost ? "DRIVER_SETTLEMENT_ADJUSTMENT" : "SETTLEMENT_ADJUSTMENT_NON_COST",
                UUID.randomUUID());
    }

    /** The named load, which must be on the trip; without one, the trip's load if it carries just one. */
    private static Load loadOnTrip(Trip trip, Load load) {
        List<Load> carried = DriverPayLineCalculator.loadsOf(trip);
        if (load == null) {
            return carried.size() == 1 ? carried.getFirst() : null;
        }
        if (carried.stream().noneMatch(other -> load.getId().equals(other.getId()))) {
            throw new BadRequestException("Adjustment load is not attributed to the supplied trip");
        }
        return load;
    }

    @Transactional
    public DriverSettlementView reverse(UUID parentId, String reason) {
        DriverSettlement parent = finalizedParent(parentId);
        if (reason == null || reason.isBlank() || reason.length() > 300) {
            throw new BadRequestException("REVERSAL_REASON_REQUIRED", "Explicit reversal reason required");
        }
        var prior = settlementRepository.findByParentSettlementIdAndSettlementType(parentId, "REVERSAL");
        if (prior.isPresent()) {
            return view(prior.get());
        }
        settlementReconciliation.reconcile(parent, lineRepository.findBySettlementIdOrderById(parentId));
        List<SettlementLine> lines = new ArrayList<>();
        for (SettlementLine original : lineRepository.findBySettlementIdOrderById(parentId)) {
            lines.add(reversalLine(parent, original, reason));
        }
        return createChild(parent, "REVERSAL", reason, lines, null);
    }

    private SettlementLine reversalLine(DriverSettlement parent, SettlementLine original, String reason) {
        String reversedClass = switch (original.getLineClass()) {
            case "EARNING", "REIMBURSEMENT" -> "DEDUCTION";
            case "DEDUCTION" -> "EARNING";
            default -> throw new BadRequestException("Unsupported settlement line class " + original.getLineClass());
        };
        return lineFactory.line(
                "REVERSAL",
                reversedClass,
                original.getTrip(),
                original.getLoad(),
                reason,
                BigDecimal.ONE,
                "REVERSAL",
                original.getAmount(),
                original.getAmount(),
                parent.getCurrency(),
                hasCostImpact(parent, original) ? "DRIVER_SETTLEMENT_REVERSAL" : "SETTLEMENT_REVERSAL_NON_COST",
                original.getId());
    }

    private DriverSettlement finalizedParent(UUID parentId) {
        DriverSettlement parent = settlementRepository
                .findByIdForUpdate(parentId)
                .orElseThrow(() -> new BadRequestException("Parent settlement not found"));
        if (!SettlementActions.FINALIZED_STATUSES.contains(parent.getStatus())) {
            throw new BadRequestException(
                    "SETTLEMENT_NOT_FINALIZED", "Corrections require a finalized parent; never unlock history");
        }
        return parent;
    }

    private static boolean hasCostImpact(DriverSettlement parent, SettlementLine line) {
        return "ORIGINAL".equals(parent.getSettlementType()) && "EARNING".equals(line.getLineClass())
                || "ADJUSTMENT".equals(parent.getSettlementType())
                        && "DRIVER_SETTLEMENT_ADJUSTMENT".equals(line.getSourceType())
                || "REVERSAL".equals(parent.getSettlementType())
                        && "DRIVER_SETTLEMENT_REVERSAL".equals(line.getSourceType());
    }

    private DriverSettlementView createChild(
            DriverSettlement parent,
            String type,
            String reason,
            List<SettlementLine> lines,
            SettlementAdjustmentRequest request) {
        Integer maxSequence = settlementRepository.findMaxSequenceForParent(parent.getId());
        DriverSettlement child = newSettlement(
                parent.getDriver(),
                parent.getPayPeriod(),
                parent.getPayPolicy(),
                parent.getPayPolicyVersion(),
                parent.getCurrency());
        child.setSettlementType(type);
        child.setParentSettlement(parent);
        child.setSequenceNumber(maxSequence == null ? 1 : maxSequence + 1);
        enterTotals(child, lines);
        child.setBonusAmount(child.getGrossEarnings());

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("parentSettlementId", parent.getId());
        input.put("type", type);
        input.put("sequence", child.getSequenceNumber());
        input.put("reason", reason);
        input.put("lines", lines.stream().map(DriverPayEngine::evidence).toList());
        if (request != null) {
            child.setRequestKey(request.idempotencyKey());
            input.put("request", request);
        }
        Map<String, Object> result = Map.ofEntries(
                Map.entry("grossEarnings", child.getGrossEarnings()),
                Map.entry("deductions", child.getDeductionAmount()),
                Map.entry("reimbursements", child.getReimbursementAmount()),
                Map.entry("settlementNet", child.getSettlementNet()));
        return save(child, lines, type, input, result);
    }

    private static Map<String, Object> evidence(SettlementLine line) {
        return Map.ofEntries(
                Map.entry("amount", line.getAmount()),
                Map.entry("class", line.getLineClass()),
                Map.entry(
                        "loadId",
                        line.getLoad() == null ? "" : line.getLoad().getId().toString()),
                Map.entry("sourceId", Objects.toString(line.getSourceId(), "")));
    }

    private static DriverSettlement newSettlement(
            Employee driver, PayPeriod period, DriverPayPolicy policy, Integer policyVersion, String currency) {
        UUID id = UUID.randomUUID();
        DriverSettlement settlement = new DriverSettlement();
        settlement.setId(id);
        settlement.setSettlementNumber("DS-" + id);
        settlement.setDriver(driver);
        settlement.setPayPeriod(period);
        settlement.setPayPolicy(policy);
        settlement.setPayPolicyVersion(policyVersion);
        settlement.setCurrency(currency);
        settlement.setStatus("CALCULATED");
        return settlement;
    }

    private void enterTotals(DriverSettlement settlement, List<SettlementLine> lines) {
        String currency = settlement.getCurrency();
        BigDecimal gross = sumClass(lines, "EARNING", currency);
        BigDecimal deductions = sumClass(lines, "DEDUCTION", currency);
        BigDecimal reimbursements = sumClass(lines, "REIMBURSEMENT", currency);
        settlement.setGrossEarnings(gross);
        settlement.setDeductionAmount(deductions);
        settlement.setReimbursementAmount(reimbursements);
        settlement.setSettlementNet(money(gross.subtract(deductions).add(reimbursements), currency));
    }

    private BigDecimal sumClass(List<SettlementLine> lines, String lineClass, String currency) {
        return money(
                lines.stream()
                        .filter(l -> lineClass.equals(l.getLineClass()))
                        .map(SettlementLine::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add),
                currency);
    }

    /** Records the snapshot, checks the settlement against its lines and saves both. */
    private DriverSettlementView save(
            DriverSettlement settlement,
            List<SettlementLine> lines,
            String calculation,
            Map<String, Object> input,
            Map<String, Object> result) {
        CalculationSnapshot snapshot = snapshotService.recordSnapshot(
                "DRIVER_SETTLEMENT",
                settlement.getId(),
                calculation,
                "DriverPayEngine",
                "2",
                "DRIVER_PAY_POLICY",
                settlement.getPayPolicy().getId(),
                String.valueOf(settlement.getPayPolicyVersion()),
                json(input),
                json(result),
                settlement.getCurrency(),
                null,
                null);
        settlement.setCalculationSnapshot(snapshot);
        settlement.setCalculatedAt(now());
        settlementReconciliation.reconcile(settlement, lines);
        settlementRepository.save(settlement);
        lines.forEach(line -> {
            line.setSettlement(settlement);
            line.setCalculationSnapshot(snapshot);
        });
        lineRepository.saveAll(lines);
        return view(settlement);
    }

    private DriverSettlementView view(DriverSettlement s) {
        List<SettlementLineView> lines = lineRepository.findBySettlementIdOrderById(s.getId()).stream()
                .map(SettlementLineView::from)
                .toList();
        return DriverSettlementView.from(s, lines);
    }

    private static void preventSourceReuse(List<SettlementLine> lines, List<SettlementLine> previous) {
        for (var line : lines) {
            for (var old : previous) {
                if ("DAILY".equals(line.getLineType())
                        && "DAILY".equals(old.getLineType())
                        && old.getBusinessDate() == null
                        && !line.getBusinessDate()
                                .isBefore(old.getSettlement().getPayPeriod().getStartDate())
                        && !line.getBusinessDate()
                                .isAfter(old.getSettlement().getPayPeriod().getEndDate())) {
                    throw new BadRequestException(
                            "SETTLEMENT_LEGACY_SOURCE_DATE_UNAVAILABLE",
                            "Overlapping historical daily pay has no snapshotted business date");
                }
                boolean same = "LOAD".equals(line.getLineType())
                        && "LOAD".equals(old.getLineType())
                        && line.getLoad() != null
                        && old.getLoad() != null
                        && line.getLoad().getId().equals(old.getLoad().getId());
                same |= "DAILY".equals(line.getLineType())
                        && "DAILY".equals(old.getLineType())
                        && line.getBusinessDate() != null
                        && line.getBusinessDate().equals(old.getBusinessDate());
                same |= Objects.equals(line.getSourceType(), old.getSourceType())
                        && line.getSourceId() != null
                        && line.getSourceId().equals(old.getSourceId())
                        && line.getLineType().equals(old.getLineType());
                if (same) {
                    throw new BadRequestException(
                            "SETTLEMENT_SOURCE_ALREADY_USED",
                            "Original driver pay source is already reserved by another settlement; use adjustment/reversal");
                }
            }
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private BigDecimal money(BigDecimal amount, String currency) {
        return lineFactory.money(amount, currency);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalStateException("Cannot snapshot payroll calculation", e);
        }
    }
}
