package pt.ua.MovingTree.security;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.AppUserRole;

/**
 * Central role-to-permission matrix used by method-level security. Keeping the
 * matrix in one evaluator makes the effective role capabilities explicit and
 * unit-testable instead of scattering role comparisons across controllers.
 */
@Component
public class PermissionEvaluator {
    private static final Map<AppUserRole, Set<Permission>> ROLE_PERMISSIONS = buildMatrix();

    public boolean hasPermission(AppUserRole role, Permission permission) {
        if (role == null || permission == null) {
            return false;
        }
        return ROLE_PERMISSIONS.getOrDefault(role, Set.of()).contains(permission);
    }

    public Set<Permission> permissionsFor(AppUserRole role) {
        if (role == null) {
            return Set.of();
        }
        return ROLE_PERMISSIONS.getOrDefault(role, Set.of());
    }

    private static Map<AppUserRole, Set<Permission>> buildMatrix() {
        Map<AppUserRole, Set<Permission>> matrix = new EnumMap<>(AppUserRole.class);

        matrix.put(AppUserRole.MUNICIPAL_ADMINISTRATOR, immutable(
                Permission.VEHICLE_TYPE_VIEW,
                Permission.USER_MANAGE,
                Permission.TEAM_VIEW,
                Permission.PAYMENT_VIEW,
                Permission.PAYMENT_CONFIG_VIEW,
                Permission.PAYMENT_CONFIG_MANAGE,
                Permission.MUNICIPAL_RULES_VIEW,
                Permission.MUNICIPAL_RULES_MANAGE,
                Permission.DASHBOARD_VIEW,
                Permission.NOTIFICATION_VIEW,
                Permission.NOTIFICATION_MANAGE));

        matrix.put(AppUserRole.FLEET_OPERATOR, immutable(
                Permission.FLEET_READ,
                Permission.FLEET_MANAGE,
                Permission.HUB_LIST,
                Permission.HUB_VIEW,
                Permission.HUB_MANAGE,
                Permission.VEHICLE_TYPE_VIEW,
                Permission.VEHICLE_TYPE_MANAGE,
                Permission.RESERVATION_VIEW,
                Permission.TRIP_VIEW,
                Permission.TICKET_MANAGE,
                Permission.TICKET_STATUS,
                Permission.TICKET_PHOTO,
                Permission.INTERVENTION_VIEW,
                Permission.TECHNICIAN_LIST,
                Permission.MAINTENANCE_NOTIFICATION,
                Permission.OCCUPANCY_ALERT_VIEW,
                Permission.NOTIFICATION_VIEW,
                Permission.NOTIFICATION_MANAGE));

        matrix.put(AppUserRole.FIELD_WORKER, immutable(
                Permission.HUB_LIST,
                Permission.HUB_BROWSE_VEHICLES,
                Permission.VEHICLE_TYPE_VIEW,
                Permission.VEHICLE_AVAILABILITY,
                Permission.VEHICLE_RECOMMENDATION,
                Permission.RESERVATION_CREATE,
                Permission.RESERVATION_VIEW,
                Permission.RESERVATION_CANCEL,
                Permission.FIELD_REPORT,
                Permission.TRIP_LIST,
                Permission.TRIP_MANAGE,
                Permission.TRIP_VIEW,
                Permission.TRIP_CHARGES,
                Permission.NOTIFICATION_VIEW,
                Permission.NOTIFICATION_MANAGE));

        matrix.put(AppUserRole.FIELD_TECHNICIAN, immutable(
                Permission.TICKET_STATUS,
                Permission.TICKET_PHOTO,
                Permission.INTERVENTION_VIEW,
                Permission.INTERVENTION_MANAGE,
                Permission.MAINTENANCE_QUEUE,
                Permission.NOTIFICATION_VIEW,
                Permission.NOTIFICATION_MANAGE));

        matrix.put(AppUserRole.CLIENT_MANAGER, immutable(
                Permission.NOTIFICATION_VIEW,
                Permission.NOTIFICATION_MANAGE));

        matrix.put(AppUserRole.PLATFORM_ADMIN, immutable(
                Permission.NOTIFICATION_VIEW,
                Permission.NOTIFICATION_MANAGE));

        return Collections.unmodifiableMap(matrix);
    }

    private static Set<Permission> immutable(Permission... permissions) {
        EnumSet<Permission> set = EnumSet.noneOf(Permission.class);
        Collections.addAll(set, permissions);
        return Collections.unmodifiableSet(set);
    }
}
