package pt.ua.MovingTree.repositories;

import pt.ua.MovingTree.enums.VehicleStatus;

public record VehicleStatusCount(VehicleStatus status, long total) {
}
