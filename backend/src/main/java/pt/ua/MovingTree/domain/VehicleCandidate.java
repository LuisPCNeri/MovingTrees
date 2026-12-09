package pt.ua.MovingTree.domain;

import pt.ua.MovingTree.enums.VehicleStatus;

public record VehicleCandidate(
        Long id,
        String uniqueSerial,
        int maxLoadKg,
        int autonomyKm,
        Double batteryPercent,
        boolean active,
        boolean deleted,
        boolean pendingMaintenance,
        boolean restrictedForTeam,
        VehicleStatus status) {
}
