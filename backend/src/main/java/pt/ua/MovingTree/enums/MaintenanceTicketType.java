package pt.ua.MovingTree.enums;

import java.util.Arrays;
import java.util.Optional;

public enum MaintenanceTicketType {
    MOTOR_OVERHEAT("motor_overheat"),
    BATTERY_FAILURE("battery_failure"),
    GPS_FAILURE("gps_failure"),
    BRAKE_FAILURE("brake_failure"),
    LOCK_FAILURE("lock_failure"),
    OTHER("other");

    private final String code;

    MaintenanceTicketType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static Optional<MaintenanceTicketType> fromCode(String code) {
        return Arrays.stream(values()).filter(type -> type.code.equals(code)).findFirst();
    }
}
