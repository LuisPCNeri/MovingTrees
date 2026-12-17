package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;

@DisplayName("Reservation validation rules")
class ReservationValidatorTest {
    private static final Instant START = Instant.parse("2030-01-01T10:00:00Z");
    private static final ReservationPeriod WITHIN_LIMIT =
            new ReservationPeriod(START, START.plusSeconds(7_200));
    private final ReservationValidator validator = new ReservationValidator();

    private static final List<List<String>> PAIRWISE_FACTOR_LEVELS = List.of(
            List.of("active", "inactive"),
            List.of("AVAILABLE", "RESERVED", "IN_USE", "MAINTENANCE", "OUT_OF_SERVICE"),
            List.of("MISSING", "BELOW_MINIMUM", "AT_MINIMUM", "ABOVE_MINIMUM"),
            List.of("allowed", "restricted"),
            List.of("within_limit", "over_limit"));

    /*
     * 23 rows cover every pair of levels across active state, vehicle status,
     * battery reading, team restriction, and reservation duration.
     */
    private static final List<PairwiseScenario> PAIRWISE_SCENARIOS = List.of(
            new PairwiseScenario(true, VehicleStatus.AVAILABLE, BatteryLevel.MISSING, false, false, "Minimum battery"),
            new PairwiseScenario(true, VehicleStatus.RESERVED, BatteryLevel.BELOW_MINIMUM, true, true, "Minimum battery"),
            new PairwiseScenario(false, VehicleStatus.IN_USE, BatteryLevel.AT_MINIMUM, false, true, "Vehicle activation"),
            new PairwiseScenario(false, VehicleStatus.MAINTENANCE, BatteryLevel.ABOVE_MINIMUM, true, false, "Vehicle activation"),
            new PairwiseScenario(true, VehicleStatus.OUT_OF_SERVICE, BatteryLevel.AT_MINIMUM, true, false, "Vehicle status"),
            new PairwiseScenario(true, VehicleStatus.MAINTENANCE, BatteryLevel.ABOVE_MINIMUM, false, true, "Maintenance"),
            new PairwiseScenario(false, VehicleStatus.AVAILABLE, BatteryLevel.MISSING, true, true, "Vehicle activation"),
            new PairwiseScenario(false, VehicleStatus.RESERVED, BatteryLevel.BELOW_MINIMUM, false, false, "Vehicle activation"),
            new PairwiseScenario(true, VehicleStatus.IN_USE, BatteryLevel.MISSING, true, false, "Minimum battery"),
            new PairwiseScenario(false, VehicleStatus.OUT_OF_SERVICE, BatteryLevel.MISSING, false, true, "Vehicle activation"),
            new PairwiseScenario(true, VehicleStatus.AVAILABLE, BatteryLevel.BELOW_MINIMUM, false, false, "Minimum battery"),
            new PairwiseScenario(true, VehicleStatus.AVAILABLE, BatteryLevel.AT_MINIMUM, false, false, null),
            new PairwiseScenario(true, VehicleStatus.AVAILABLE, BatteryLevel.ABOVE_MINIMUM, false, false, null),
            new PairwiseScenario(true, VehicleStatus.RESERVED, BatteryLevel.MISSING, false, false, "Minimum battery"),
            new PairwiseScenario(true, VehicleStatus.RESERVED, BatteryLevel.AT_MINIMUM, false, false, null),
            new PairwiseScenario(true, VehicleStatus.RESERVED, BatteryLevel.ABOVE_MINIMUM, false, false, null),
            new PairwiseScenario(true, VehicleStatus.IN_USE, BatteryLevel.BELOW_MINIMUM, false, false, "Minimum battery"),
            new PairwiseScenario(true, VehicleStatus.IN_USE, BatteryLevel.ABOVE_MINIMUM, false, false, null),
            new PairwiseScenario(true, VehicleStatus.MAINTENANCE, BatteryLevel.MISSING, false, false, "Maintenance"),
            new PairwiseScenario(true, VehicleStatus.MAINTENANCE, BatteryLevel.BELOW_MINIMUM, false, false, "Maintenance"),
            new PairwiseScenario(true, VehicleStatus.MAINTENANCE, BatteryLevel.AT_MINIMUM, false, false, "Maintenance"),
            new PairwiseScenario(true, VehicleStatus.OUT_OF_SERVICE, BatteryLevel.BELOW_MINIMUM, false, false, "Vehicle status"),
            new PairwiseScenario(true, VehicleStatus.OUT_OF_SERVICE, BatteryLevel.ABOVE_MINIMUM, false, false, "Vehicle status"));

    @Test
    @DisplayName("Rejects a deactivated vehicle by the vehicle activation rule")
    @Requirement("MT-37")
    void rejectsDeactivatedVehicle() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(false, VehicleStatus.AVAILABLE, 100.0, false, WITHIN_LIMIT));

        assertEquals("Vehicle activation", exception.getRule());
        assertEquals("Vehicle activation rule violated: vehicle is deactivated", exception.getMessage());
    }

    @Test
    @DisplayName("Rejects a vehicle with pending maintenance")
    @Requirement({"MT-37", "MT-45"})
    void rejectsPendingMaintenance() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.MAINTENANCE, 100.0, false, WITHIN_LIMIT));

        assertEquals("Maintenance", exception.getRule());
        assertEquals("Maintenance rule violated: vehicle has pending maintenance", exception.getMessage());
    }

    @Test
    @DisplayName("Rejects an out-of-service vehicle")
    @Requirement("MT-37")
    void rejectsOutOfServiceVehicle() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.OUT_OF_SERVICE, 100.0, false, WITHIN_LIMIT));

        assertEquals("Vehicle status", exception.getRule());
        assertEquals("Vehicle status rule violated: vehicle is out of service", exception.getMessage());
    }

    @Test
    @DisplayName("Rejects a vehicle below the municipal minimum battery level")
    @Requirement({"MT-37", "MT-45"})
    void rejectsInsufficientBattery() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.AVAILABLE, 24.0, false, WITHIN_LIMIT));

        assertEquals("Minimum battery", exception.getRule());
        assertEquals("Minimum battery rule violated: battery is below 25%", exception.getMessage());
    }

    @Test
    @DisplayName("Rejects a vehicle type restricted for the team")
    @Requirement("MT-37")
    void rejectsVehicleTypeNotAllowedForTeam() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.AVAILABLE, 100.0, true, WITHIN_LIMIT));

        assertEquals("Team vehicle type", exception.getRule());
        assertEquals("Team vehicle type rule violated: vehicle type is not allowed for the team",
                exception.getMessage());
    }

    @Test
    @DisplayName("Accepts the exact maximum reservation duration")
    @Requirement("MT-37")
    void acceptsExactMaximumDuration() {
        assertDoesNotThrow(() ->
                validate(true, VehicleStatus.AVAILABLE, 100.0, false, WITHIN_LIMIT));
    }

    @Test
    @DisplayName("Rejects a reservation one minute above the maximum duration")
    @Requirement("MT-37")
    void rejectsDurationOneMinuteAboveMaximum() {
        ReservationPeriod tooLong = new ReservationPeriod(START, START.plusSeconds(7_260));

        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.AVAILABLE, 100.0, false, tooLong));

        assertEquals("Maximum duration", exception.getRule());
        assertEquals("Maximum duration rule violated: period exceeds 120 minutes", exception.getMessage());
    }

    private void validate(
            boolean active,
            VehicleStatus status,
            Double batteryPercent,
            boolean restricted,
            ReservationPeriod period) {
        validator.validate(active, status, batteryPercent, restricted, period, 120, 25);
    }

    @Test
    @DisplayName("Rejects reservations until the simulator reports a battery level")
    @Requirement({"MT-37", "MT-45"})
    void rejectsMissingSimulatorBatteryReading() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.AVAILABLE, null, false, WITHIN_LIMIT));

        assertEquals("Minimum battery", exception.getRule());
        assertEquals("Minimum battery rule violated: no battery reading has been received from the simulator",
                exception.getMessage());
    }

    @Test
    @DisplayName("Covers every pair of reservation validation factor levels")
    @Requirement({"MT-37", "MT-45"})
    void coversReservationValidationFactorsPairwise() {
        assertPairwiseCoverage();

        for (PairwiseScenario scenario : PAIRWISE_SCENARIOS) {
            ReservationPeriod period = scenario.overLimit()
                    ? new ReservationPeriod(START, START.plusSeconds(7_260))
                    : WITHIN_LIMIT;

            if (scenario.expectedRule() == null) {
                assertDoesNotThrow(
                        () -> validate(
                                scenario.active(),
                                scenario.status(),
                                scenario.batteryLevel().percent(),
                                scenario.restricted(),
                                period),
                        scenario.toString());
                continue;
            }

            ReservationRuleViolationException exception = assertThrows(
                    ReservationRuleViolationException.class,
                    () -> validate(
                            scenario.active(),
                            scenario.status(),
                            scenario.batteryLevel().percent(),
                            scenario.restricted(),
                            period),
                    scenario.toString());
            assertEquals(scenario.expectedRule(), exception.getRule(), scenario.toString());
        }
    }

    private static void assertPairwiseCoverage() {
        Set<String> observedPairs = new HashSet<>();
        for (PairwiseScenario scenario : PAIRWISE_SCENARIOS) {
            List<String> values = scenario.factorValues();
            for (int first = 0; first < values.size(); first++) {
                for (int second = first + 1; second < values.size(); second++) {
                    observedPairs.add(pairKey(first, values.get(first), second, values.get(second)));
                }
            }
        }

        for (int first = 0; first < PAIRWISE_FACTOR_LEVELS.size(); first++) {
            for (int second = first + 1; second < PAIRWISE_FACTOR_LEVELS.size(); second++) {
                for (String firstValue : PAIRWISE_FACTOR_LEVELS.get(first)) {
                    for (String secondValue : PAIRWISE_FACTOR_LEVELS.get(second)) {
                        assertTrue(
                                observedPairs.contains(pairKey(first, firstValue, second, secondValue)),
                                "Missing pair: " + firstValue + " / " + secondValue
                                        + " for factors " + first + " / " + second);
                    }
                }
            }
        }
    }

    private static String pairKey(int first, String firstValue, int second, String secondValue) {
        return first + ":" + firstValue + "|" + second + ":" + secondValue;
    }

    private enum BatteryLevel {
        MISSING(null),
        BELOW_MINIMUM(24.0),
        AT_MINIMUM(25.0),
        ABOVE_MINIMUM(26.0);

        private final Double percent;

        BatteryLevel(Double percent) {
            this.percent = percent;
        }

        Double percent() {
            return percent;
        }
    }

    private record PairwiseScenario(
            boolean active,
            VehicleStatus status,
            BatteryLevel batteryLevel,
            boolean restricted,
            boolean overLimit,
            String expectedRule) {
        List<String> factorValues() {
            return List.of(
                    active ? "active" : "inactive",
                    status.name(),
                    batteryLevel.name(),
                    restricted ? "restricted" : "allowed",
                    overLimit ? "over_limit" : "within_limit");
        }
    }
}
