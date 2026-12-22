package com.company.logicstic.service.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.DriverSettlement;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.SettlementLineRepository;
import com.company.logicstic.repository.ShipmentCostRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SettlementCostProjectorTest {

    @Mock
    private SettlementLineRepository lineRepository;

    @Mock
    private ShipmentCostRepository shipmentCostRepository;

    @InjectMocks
    private SettlementCostProjector projector;

    private final DriverSettlement settlement = new DriverSettlement();
    private final Load load = new Load();

    @BeforeEach
    void setUp() {
        load.setId(UUID.randomUUID());
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        settlement.setId(UUID.randomUUID());
        settlement.setSettlementNumber("DS-1");
        settlement.setDriver(driver);
        settlement.setLockedAt(OffsetDateTime.parse("2026-12-01T00:00:00Z"));
    }

    @Test
    void onlyTheEarningsOfALoadOrTripAreDriverCost() {
        SettlementLine earning = line("EARNING", "TRIP_ASSIGNMENT", "125", load);
        lines(
                earning,
                line("REIMBURSEMENT", "EXPENSE", "50", load),
                line("DEDUCTION", "EXPENSE", "20", load),
                line("EARNING", "PAY_PERIOD", "1000", null));

        projector.project(settlement);

        ShipmentCost cost = savedCost();
        assertThat(cost.getSourceType()).isEqualTo("DRIVER_SETTLEMENT");
        assertThat(cost.getSourceId()).isEqualTo(earning.getId());
        assertThat(cost.getAmount()).isEqualByComparingTo("125");
        assertThat(cost.getLoad()).isSameAs(load);
        assertThat(cost.getIncurredAt()).isEqualTo(settlement.getLockedAt());
    }

    @Test
    void aReversalTakesTheCostBack() {
        settlement.setSettlementType("REVERSAL");
        lines(
                line("DEDUCTION", "DRIVER_SETTLEMENT_REVERSAL", "125", load),
                line("DEDUCTION", "SETTLEMENT_REVERSAL_NON_COST", "50", load));

        projector.project(settlement);

        assertThat(savedCost().getAmount()).isEqualByComparingTo("-125");
    }

    @Test
    void aCostThatIsAlreadyEnteredIsKeptOnlyWhenItIsTheSame() {
        SettlementLine earning = line("EARNING", "TRIP_ASSIGNMENT", "125", load);
        lines(earning);
        ShipmentCost entered = new ShipmentCost();
        entered.setAmount(new BigDecimal("125.00"));
        entered.setCurrency("USD");
        entered.setLoad(load);
        entered.setDriver(settlement.getDriver());
        entered.setCostBasis("ACTUAL");
        entered.setStatus("POSTED");
        when(shipmentCostRepository.findBySourceTypeAndSourceId("DRIVER_SETTLEMENT", earning.getId()))
                .thenReturn(Optional.of(entered));

        projector.project(settlement);
        entered.setAmount(new BigDecimal("124"));

        assertThatThrownBy(() -> projector.project(settlement))
                .isInstanceOfSatisfying(
                        BadRequestException.class,
                        error -> assertThat(error.getCode()).isEqualTo("SETTLEMENT_COST_SOURCE_CONFLICT"));
        verify(shipmentCostRepository, never()).save(any());
    }

    private void lines(SettlementLine... lines) {
        when(lineRepository.findBySettlementIdOrderById(settlement.getId())).thenReturn(List.of(lines));
    }

    private ShipmentCost savedCost() {
        ArgumentCaptor<ShipmentCost> cost = ArgumentCaptor.forClass(ShipmentCost.class);
        verify(shipmentCostRepository).save(cost.capture());
        return cost.getValue();
    }

    private static SettlementLine line(String lineClass, String sourceType, String amount, Load load) {
        SettlementLine line = new SettlementLine();
        line.setId(UUID.randomUUID());
        line.setLineClass(lineClass);
        line.setSourceType(sourceType);
        line.setAmount(new BigDecimal(amount));
        line.setCurrency("USD");
        line.setLoad(load);
        return line;
    }
}
