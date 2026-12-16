package pt.ua.MovingTree.domain;

import java.util.List;
import java.util.stream.Collectors;

public record Recommendation(
        RecommendationCriteria criteria,
        List<VehicleCandidate> vehicles,
        List<UnmetRequirement> unmetRequirements) {
    public Recommendation {
        vehicles = List.copyOf(vehicles);
        unmetRequirements = List.copyOf(unmetRequirements);
    }

    public boolean hasVehicles() {
        return !vehicles.isEmpty();
    }

    public String noMatchMessage() {
        if (hasVehicles()) {
            return null;
        }
        if (unmetRequirements.isEmpty()) {
            return "No available vehicle meets all the requirements.";
        }
        String requirements = unmetRequirements.stream()
                .map(requirement -> requirement.describe(criteria))
                .collect(Collectors.joining(" or "));
        return "No available vehicle can " + requirements + ".";
    }
}
