package com.company.logicstic.service.payroll;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.entity.Trip;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Builds settlement lines. Every amount is rounded to the money scale of its currency. */
@Component
@RequiredArgsConstructor
public class SettlementLineFactory {
    private final FinancialRoundingPolicy rounding;

    SettlementLine line(
            String type,
            String lineClass,
            Trip trip,
            Load load,
            String description,
            BigDecimal quantity,
            String unit,
            BigDecimal rate,
            BigDecimal amount,
            String currency,
            String sourceType,
            UUID sourceId) {
        SettlementLine l = new SettlementLine();
        l.setLineType(type);
        l.setLineClass(lineClass);
        l.setTrip(trip);
        l.setLoad(load);
        l.setDescription(description);
        l.setQuantity(quantity);
        l.setUnit(unit);
        l.setRate(rate);
        l.setAmount(money(amount, currency));
        l.setCurrency(currency);
        l.setSourceType(sourceType);
        l.setSourceId(sourceId);
        return l;
    }

    BigDecimal money(BigDecimal amount, String currency) {
        return rounding.money(amount, currency, FinancialRoundingPolicy.Boundary.ALLOCATION);
    }
}
