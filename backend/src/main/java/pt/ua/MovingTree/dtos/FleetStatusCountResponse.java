package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.enums.VehicleStatus;

public record FleetStatusCountResponse(VehicleStatus status, long count) {
}
