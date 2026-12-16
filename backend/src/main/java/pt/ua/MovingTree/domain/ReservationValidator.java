package pt.ua.MovingTree.domain;

import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;

@Component
public class ReservationValidator {
    public void validate(
            boolean vehicleActive,
            VehicleStatus vehicleStatus,   
            Double batteryPercent,
            boolean vehicleTypeRestricted,
            ReservationPeriod period,
            int maxDurationMinutes,
            int minBatteryPercent) {
        if (!vehicleActive) {
            throw new ReservationRuleViolationException(
                    "Vehicle activation", "vehicle is deactivated");
        }
        if (vehicleStatus == VehicleStatus.MAINTENANCE) {
            throw new ReservationRuleViolationException(
                    "Maintenance", "vehicle has pending maintenance");
        }
        if (vehicleStatus == VehicleStatus.OUT_OF_SERVICE) {
            throw new ReservationRuleViolationException(
                    "Vehicle status", "vehicle is out of service");
        }
        if (batteryPercent == null) {
            throw new ReservationRuleViolationException(
                    "Minimum battery", "no battery reading has been received from the simulator");
        }
        if (batteryPercent < minBatteryPercent) {
            throw new ReservationRuleViolationException(
                    "Minimum battery", "battery is below " + minBatteryPercent + "%");
        }
        if (vehicleTypeRestricted) {
            throw new ReservationRuleViolationException(
                    "Team vehicle type", "vehicle type is not allowed for the team");
        }
        if (period.exceedsMaximumDuration(maxDurationMinutes)) {
            throw new ReservationRuleViolationException(
                    "Maximum duration", "period exceeds " + maxDurationMinutes + " minutes");
        }
    }
}
