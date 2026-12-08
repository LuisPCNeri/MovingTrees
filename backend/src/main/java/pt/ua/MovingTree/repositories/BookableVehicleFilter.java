package pt.ua.MovingTree.repositories;

public record BookableVehicleFilter(
        Long municipalityId,
        Long hubId,
        Long typeId,
        Integer minLoad,
        Integer minAutonomy,
        Double minBatteryPercent) {
    public BookableVehicleFilter {
        if (municipalityId == null || municipalityId <= 0) {
            throw new IllegalArgumentException("municipalityId must be a positive id");
        }
        if (hubId != null && hubId <= 0) {
            throw new IllegalArgumentException("hubId must be a positive id");
        }
        if (typeId != null && typeId <= 0) {
            throw new IllegalArgumentException("typeId must be a positive id");
        }
        if (minLoad != null && minLoad < 0) {
            throw new IllegalArgumentException("minLoad must be non-negative");
        }
        if (minAutonomy != null && minAutonomy < 0) {
            throw new IllegalArgumentException("minAutonomy must be non-negative");
        }
        if (minBatteryPercent != null
                && (!Double.isFinite(minBatteryPercent) || minBatteryPercent < 0 || minBatteryPercent > 100)) {
            throw new IllegalArgumentException("minBatteryPercent must be between 0 and 100");
        }
    }

    public static BookableVehicleFilter forMunicipality(Long municipalityId) {
        return new BookableVehicleFilter(municipalityId, null, null, null, null, null);
    }
}
