package pt.ua.MovingTree.domain;

public record RecommendationCriteria(int loadKg, int distanceKm) {
    public RecommendationCriteria {
        if (loadKg <= 0) {
            throw new IllegalArgumentException("loadKg must be greater than 0");
        }
        if (distanceKm <= 0) {
            throw new IllegalArgumentException("distanceKm must be greater than 0");
        }
    }
}
