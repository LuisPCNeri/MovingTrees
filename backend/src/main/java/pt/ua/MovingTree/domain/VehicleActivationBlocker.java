package pt.ua.MovingTree.domain;

public enum VehicleActivationBlocker {
    OPEN_MAINTENANCE_TICKET("open maintenance ticket"),
    INSUFFICIENT_BATTERY("insufficient battery"),
    ACTIVE_FAULT("active fault");

    private final String description;

    VehicleActivationBlocker(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
