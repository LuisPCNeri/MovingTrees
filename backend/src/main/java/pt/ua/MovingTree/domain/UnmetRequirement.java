package pt.ua.MovingTree.domain;

public enum UnmetRequirement {
    LOAD,
    DISTANCE;

    public String describe(RecommendationCriteria criteria) {
        return switch (this) {
            case LOAD -> "carry " + criteria.loadKg() + " kg";
            case DISTANCE -> "cover " + criteria.distanceKm() + " km";
        };
    }
}
