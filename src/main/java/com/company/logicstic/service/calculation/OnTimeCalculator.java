package com.company.logicstic.service.calculation;

import static com.company.logicstic.common.FinancialRoundingPolicy.Boundary.REPORT;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.dto.report.OtdReport;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.LoadRepository.DeliveryTimes;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OnTimeCalculator {
    private final LoadRepository loadRepository;
    private final FinancialRoundingPolicy rounding;

    @Transactional(readOnly = true)
    public OtdReport calculate(OffsetDateTime from, OffsetDateTime to) {
        int eligible = 0;
        int onTime = 0;
        long lateMillis = 0;
        for (DeliveryTimes load : loadRepository.findDeliveryTimes(from, to)) {
            OffsetDateTime deadline = load.requestedDeliveryDate();
            if (deadline == null) {
                continue;
            }
            eligible++;
            if (load.deliveredAt().isAfter(deadline)) {
                lateMillis += Duration.between(deadline, load.deliveredAt()).toMillis();
            } else {
                onTime++;
            }
        }
        if (eligible == 0) {
            return new OtdReport(0, 0, null, null);
        }
        BigDecimal pct = rounding.divide(BigDecimal.valueOf(onTime * 100L), BigDecimal.valueOf(eligible), 2, REPORT);
        BigDecimal averageDelay =
                rounding.divide(BigDecimal.valueOf(lateMillis), BigDecimal.valueOf(eligible * 60000L), 2, REPORT);
        return new OtdReport(eligible, onTime, pct, averageDelay);
    }
}
