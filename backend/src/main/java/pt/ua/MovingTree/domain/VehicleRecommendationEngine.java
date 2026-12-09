package pt.ua.MovingTree.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.VehicleStatus;

@Component
public class VehicleRecommendationEngine {
    private static final Comparator<VehicleCandidate> BY_SUITABILITY =
            Comparator.comparingInt(VehicleCandidate::maxLoadKg)
                    .thenComparingInt(VehicleCandidate::autonomyKm)
                    .thenComparing(VehicleCandidate::batteryPercent, Comparator.reverseOrder())
                    .thenComparing(VehicleCandidate::uniqueSerial, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(VehicleCandidate::id, Comparator.nullsLast(Comparator.naturalOrder()));

    public Recommendation recommend(
            RecommendationCriteria criteria,
            double minBatteryPercent,
            List<VehicleCandidate> candidates) {
        Objects.requireNonNull(criteria, "criteria is required");
        Objects.requireNonNull(candidates, "candidates is required");
        if (!Double.isFinite(minBatteryPercent) || minBatteryPercent < 0 || minBatteryPercent > 100) {
            throw new IllegalArgumentException("minBatteryPercent must be between 0 and 100");
        }
        if (candidates.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("candidates must not contain null");
        }

        List<VehicleCandidate> available = candidates.stream()
                .filter(candidate -> isAvailable(candidate, minBatteryPercent))
                .toList();

        List<VehicleCandidate> suitable = available.stream()
                .filter(candidate -> candidate.maxLoadKg() >= criteria.loadKg())
                .filter(candidate -> candidate.autonomyKm() >= criteria.distanceKm())
                .sorted(BY_SUITABILITY)
                .toList();

        List<UnmetRequirement> unmetRequirements = new ArrayList<>();
        if (available.stream().noneMatch(candidate -> candidate.maxLoadKg() >= criteria.loadKg())) {
            unmetRequirements.add(UnmetRequirement.LOAD);
        }
        if (available.stream().noneMatch(candidate -> candidate.autonomyKm() >= criteria.distanceKm())) {
            unmetRequirements.add(UnmetRequirement.DISTANCE);
        }

        return new Recommendation(criteria, suitable, unmetRequirements);
    }

    private boolean isAvailable(VehicleCandidate candidate, double minBatteryPercent) {
        return !candidate.deleted()
                && candidate.active()
                && candidate.status() == VehicleStatus.AVAILABLE
                && !candidate.pendingMaintenance()
                && !candidate.restrictedForTeam()
                && candidate.batteryPercent() != null
                && candidate.batteryPercent() >= minBatteryPercent;
    }
}
