package pt.ua.MovingTree.dtos;

import java.util.List;

public record FleetSummaryResponse(List<FleetStatusCountResponse> counts) {
}
