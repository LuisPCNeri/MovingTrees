package pt.ua.MovingTree.security;

/**
 * Role-derived capabilities implemented by the REST API. A permission is the
 * unit checked by the method-level authorization aspect; the municipality is
 * always taken from the caller session and enforced separately.
 */
public enum Permission {
    FLEET_READ,
    FLEET_MANAGE,
    HUB_LIST,
    HUB_VIEW,
    HUB_MANAGE,
    HUB_BROWSE_VEHICLES,
    VEHICLE_TYPE_VIEW,
    VEHICLE_TYPE_MANAGE,
    VEHICLE_AVAILABILITY,
    VEHICLE_RECOMMENDATION,
    RESERVATION_CREATE,
    RESERVATION_VIEW,
    RESERVATION_CANCEL,
    FIELD_REPORT,
    TRIP_LIST,
    TRIP_MANAGE,
    TRIP_VIEW,
    TRIP_CHARGES,
    TICKET_MANAGE,
    TICKET_STATUS,
    TICKET_PHOTO,
    INTERVENTION_VIEW,
    INTERVENTION_MANAGE,
    TECHNICIAN_LIST,
    MAINTENANCE_QUEUE,
    MAINTENANCE_NOTIFICATION,
    OCCUPANCY_ALERT_VIEW,
    NOTIFICATION_VIEW,
    NOTIFICATION_MANAGE,
    USER_MANAGE,
    TEAM_VIEW,
    PAYMENT_VIEW,
    PAYMENT_CONFIG_VIEW,
    PAYMENT_CONFIG_MANAGE,
    MUNICIPAL_RULES_VIEW,
    MUNICIPAL_RULES_MANAGE,
    DASHBOARD_VIEW
}
