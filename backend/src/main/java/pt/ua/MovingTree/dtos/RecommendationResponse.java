package pt.ua.MovingTree.dtos;

import java.util.List;

public record RecommendationResponse(
        Long hubId,
        int requiredLoadKg,
        int requiredDistanceKm,
        List<Suggestion> vehicles,
        List<String> unmet,
        String message) {
    public RecommendationResponse {
        vehicles = List.copyOf(vehicles);
        unmet = List.copyOf(unmet);
    }

    public record Suggestion(
            Long id,
            String uniqueSerial,
            String type,
            Double batteryPercent,
            int maxLoadKg,
            int autonomyKm) {
    }
}
