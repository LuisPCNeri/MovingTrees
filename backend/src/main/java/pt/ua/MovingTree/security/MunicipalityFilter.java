package pt.ua.MovingTree.security;

/**
 * Hibernate filter used to make municipality scoping mandatory for every
 * repository query executed inside an authenticated request. Repository
 * methods are wrapped by {@link MunicipalityFilterAspect}, which enables the
 * filter with the caller's municipality and keeps it active for the whole
 * transaction.
 */
public final class MunicipalityFilter {
    public static final String NAME = "callerMunicipality";
    public static final String PARAMETER = "municipalityId";

    public static final String DIRECT_CONDITION = "{alias}.municipality_id = :" + PARAMETER;
    public static final String VEHICLE_CONDITION =
            "{alias}.vehicle_id in (select filtered_vehicle.id from vehicle filtered_vehicle"
                    + " where filtered_vehicle.municipality_id = :" + PARAMETER + ")";
    public static final String RESERVATION_CONDITION =
            "{alias}.reservation_id in (select filtered_reservation.id from reservation filtered_reservation"
                    + " where filtered_reservation.municipality_id = :" + PARAMETER + ")";
    public static final String HUB_CONDITION =
            "{alias}.hub_id in (select filtered_hub.id from hub filtered_hub"
                    + " where filtered_hub.municipality_id = :" + PARAMETER + ")";
    public static final String RECIPIENT_CONDITION =
            "{alias}.recipient_id in (select filtered_user.id from app_user filtered_user"
                    + " where filtered_user.municipality_id = :" + PARAMETER + ")";

    private MunicipalityFilter() {
    }
}
