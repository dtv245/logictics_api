package com.company.logicstic.service.payroll;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.entity.DriverSettlement;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.SettlementLineRepository;
import com.company.logicstic.repository.ShipmentCostRepository;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Enters the pay lines of a locked settlement into the cost ledger of their load or trip, once. */
@Component
@RequiredArgsConstructor
public class SettlementCostProjector {
    private final SettlementLineRepository lineRepository;
    private final ShipmentCostRepository shipmentCostRepository;

    void project(DriverSettlement settlement) {
        for (SettlementLine line : lineRepository.findBySettlementIdOrderById(settlement.getId())) {
            if (line.getLoad() == null && line.getTrip() == null) {
                continue;
            }
            String source = costSource(settlement, line);
            if (source == null) {
                continue;
            }
            BigDecimal amount =
                    "DEDUCTION".equals(line.getLineClass()) ? line.getAmount().negate() : line.getAmount();
            if (amount.signum() == 0) {
                continue;
            }
            var prior = shipmentCostRepository.findBySourceTypeAndSourceId(source, line.getId());
            if (prior.isPresent()) {
                requireSameCost(prior.get(), settlement, line, amount);
            } else {
                shipmentCostRepository.save(cost(settlement, line, source, amount));
            }
        }
    }

    /** Null for a line that is no driver cost, such as a reimbursement or a fine kept from the pay. */
    private static String costSource(DriverSettlement settlement, SettlementLine line) {
        return switch (settlement.getSettlementType()) {
            case "ORIGINAL" -> "EARNING".equals(line.getLineClass()) ? "DRIVER_SETTLEMENT" : null;
            case "REVERSAL" ->
                "DRIVER_SETTLEMENT_REVERSAL".equals(line.getSourceType()) ? "DRIVER_SETTLEMENT_REVERSAL" : null;
            case "ADJUSTMENT" ->
                "DRIVER_SETTLEMENT_ADJUSTMENT".equals(line.getSourceType())
                                && Set.of("EARNING", "DEDUCTION").contains(line.getLineClass())
                        ? "DRIVER_SETTLEMENT_ADJUSTMENT"
                        : null;
            default -> null;
        };
    }

    private static void requireSameCost(
            ShipmentCost cost, DriverSettlement settlement, SettlementLine line, BigDecimal amount) {
        CurrencyGuard.requireSameCurrency(line.getCurrency(), cost.getCurrency());
        if (cost.getAmount().compareTo(amount) != 0
                || !Objects.equals(id(cost.getLoad()), id(line.getLoad()))
                || !Objects.equals(id(cost.getTrip()), id(line.getTrip()))
                || cost.getDriver() == null
                || !cost.getDriver().getId().equals(settlement.getDriver().getId())
                || !"ACTUAL".equals(cost.getCostBasis())
                || !Set.of("APPROVED", "POSTED").contains(cost.getStatus())) {
            throw new BadRequestException(
                    "SETTLEMENT_COST_SOURCE_CONFLICT",
                    "Existing projected cost differs from finalized settlement line");
        }
    }

    private static UUID id(Load load) {
        return load == null ? null : load.getId();
    }

    private static UUID id(Trip trip) {
        return trip == null ? null : trip.getId();
    }

    private static ShipmentCost cost(
            DriverSettlement settlement, SettlementLine line, String source, BigDecimal amount) {
        ShipmentCost cost = new ShipmentCost();
        cost.setLoad(line.getLoad());
        cost.setTrip(line.getTrip());
        cost.setDriver(settlement.getDriver());
        cost.setCategory("DRIVER");
        cost.setCostBasis("ACTUAL");
        cost.setStatus("APPROVED");
        cost.setApprovedAt(settlement.getLockedAt());
        cost.setApprovedBy(settlement.getLockedBy());
        cost.setSourceType(source);
        cost.setSourceId(line.getId());
        cost.setAmount(amount);
        cost.setCurrency(line.getCurrency());
        cost.setCalculationSnapshot(line.getCalculationSnapshot());
        cost.setNote("Locked settlement " + settlement.getSettlementNumber() + " / " + line.getDescription());
        cost.setIncurredAt(settlement.getLockedAt());
        return cost;
    }
}
