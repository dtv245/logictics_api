package com.company.logicstic.service.trip;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.TripStop;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class TripTruckRulesTest {

    private static final double FIVE_TONNES = 11_023.11;
    private static final double EIGHT_TONNES = 17_636.98;

    private final Load first = load(FIVE_TONNES);
    private final Load second = load(EIGHT_TONNES);

    @Test
    void loadsOnBoardTogetherAddUpAndLoadsThatFollowEachOtherDoNot() {
        assertHeaviest(
                "13000.00",
                stop(first, "PICKUP"),
                stop(second, "PICKUP"),
                stop(first, "DELIVERY"),
                stop(second, "DELIVERY"));
        assertHeaviest(
                "8000.00",
                stop(first, "PICKUP"),
                stop(first, "DELIVERY"),
                stop(second, "PICKUP"),
                stop(second, "DELIVERY"));
    }

    @Test
    void onlyWhatIsStillAheadCounts() {
        // Both were on board earlier today; now only the second one is.
        assertHeaviest(
                "8000.00",
                done(stop(first, "PICKUP")),
                done(stop(second, "PICKUP")),
                done(stop(first, "DELIVERY")),
                stop(second, "DELIVERY"));
    }

    @Test
    void finishedLoadsUnknownWeightsAndLowerCaseStopTypesAreHandled() {
        first.setStatus("CANCELLED");
        assertHeaviest("8000.00", stop(first, "pickup"), stop(load(null), "pickup"), stop(second, "pickup"));
        assertHeaviest("0", stop(load(null), "PICKUP"));
        assertHeaviest("0");
    }

    private static void assertHeaviest(String kilograms, TripStop... plan) {
        assertEquals(
                0,
                new BigDecimal(kilograms).compareTo(TripTruckRules.heaviestOnBoard(List.of(plan))),
                () -> "expected " + kilograms + " kg, got " + TripTruckRules.heaviestOnBoard(List.of(plan)));
    }

    private static Load load(Double weightLbs) {
        Load load = new Load();
        load.setStatus("ASSIGNED");
        load.setWeightLbs(weightLbs);
        return load;
    }

    private static TripStop stop(Load load, String type) {
        TripStop stop = new TripStop();
        stop.setLoad(load);
        stop.setType(type);
        stop.setStatus("PENDING");
        return stop;
    }

    private static TripStop done(TripStop stop) {
        stop.setStatus("DEPARTED");
        return stop;
    }
}
