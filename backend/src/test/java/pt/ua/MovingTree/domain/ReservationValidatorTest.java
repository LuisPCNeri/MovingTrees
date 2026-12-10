package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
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
    @Requirement({"MT-37", "MT-45", "MT-50"})
    void rejectsInsufficientBattery() {
        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> validate(true, VehicleStatus.AVAILABLE, 24.0, false, WITHIN_LIMIT));

        assertEquals("Minimum battery", exception.getRule());
        assertEquals("Minimum battery rule violated: battery is below 25%", exception.getMessage());
    }

    @Test
    @DisplayName("Rejects a vehicle type restricted for the team")
    @Requirement({"MT-37", "MT-50"})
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
    @Requirement({"MT-37", "MT-50"})
    void acceptsExactMaximumDuration() {
        assertDoesNotThrow(() ->
                validate(true, VehicleStatus.AVAILABLE, 100.0, false, WITHIN_LIMIT));
    }

    @Test
    @DisplayName("Rejects a reservation one minute above the maximum duration")
    @Requirement({"MT-37", "MT-50"})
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
}
