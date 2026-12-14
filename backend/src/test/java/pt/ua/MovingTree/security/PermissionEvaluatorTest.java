package pt.ua.MovingTree.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pt.ua.MovingTree.enums.AppUserRole;

class PermissionEvaluatorTest {

    private final PermissionEvaluator evaluator = new PermissionEvaluator();

    @ParameterizedTest(name = "{0} can {1}")
    @MethodSource("grantedPermissions")
    void grantsPermissionsForRole(AppUserRole role, Permission permission) {
        assertTrue(evaluator.hasPermission(role, permission));
    }

    @ParameterizedTest(name = "{0} cannot {1}")
    @MethodSource("deniedPermissions")
    void deniesPermissionsForRole(AppUserRole role, Permission permission) {
        assertFalse(evaluator.hasPermission(role, permission));
    }

    @ParameterizedTest(name = "{0} always sees notifications")
    @MethodSource("roles")
    void everyRoleCanReadAndManageNotifications(AppUserRole role) {
        assertTrue(evaluator.hasPermission(role, Permission.NOTIFICATION_VIEW));
        assertTrue(evaluator.hasPermission(role, Permission.NOTIFICATION_MANAGE));
    }

    @Test
    void deniesUnknownCaller() {
        assertFalse(evaluator.hasPermission(null, Permission.FLEET_READ));
        assertFalse(evaluator.hasPermission(AppUserRole.FIELD_WORKER, null));
        assertTrue(evaluator.permissionsFor(null).isEmpty());
    }

    @Test
    void clientManagerAndPlatformAdminHaveNoOperationalPermissions() {
        Set<Permission> operational = EnumSet.complementOf(EnumSet.of(
                Permission.NOTIFICATION_VIEW, Permission.NOTIFICATION_MANAGE));
        for (AppUserRole role : Set.of(AppUserRole.CLIENT_MANAGER, AppUserRole.PLATFORM_ADMIN)) {
            for (Permission permission : operational) {
                assertFalse(evaluator.hasPermission(role, permission), role + " must not have " + permission);
            }
        }
    }

    private static Stream<Arguments> grantedPermissions() {
        return Stream.of(
                Arguments.of(AppUserRole.MUNICIPAL_ADMINISTRATOR, Permission.USER_MANAGE),
                Arguments.of(AppUserRole.MUNICIPAL_ADMINISTRATOR, Permission.PAYMENT_CONFIG_MANAGE),
                Arguments.of(AppUserRole.MUNICIPAL_ADMINISTRATOR, Permission.DASHBOARD_VIEW),
                Arguments.of(AppUserRole.FLEET_OPERATOR, Permission.FLEET_MANAGE),
                Arguments.of(AppUserRole.FLEET_OPERATOR, Permission.TICKET_MANAGE),
                Arguments.of(AppUserRole.FLEET_OPERATOR, Permission.OCCUPANCY_ALERT_VIEW),
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.RESERVATION_CREATE),
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.FIELD_REPORT),
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.TRIP_MANAGE),
                Arguments.of(AppUserRole.FIELD_TECHNICIAN, Permission.INTERVENTION_MANAGE),
                Arguments.of(AppUserRole.FIELD_TECHNICIAN, Permission.MAINTENANCE_QUEUE));
    }

    private static Stream<Arguments> deniedPermissions() {
        return Stream.of(
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.USER_MANAGE),
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.FLEET_READ),
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.DASHBOARD_VIEW),
                Arguments.of(AppUserRole.FIELD_WORKER, Permission.TICKET_MANAGE),
                Arguments.of(AppUserRole.FLEET_OPERATOR, Permission.USER_MANAGE),
                Arguments.of(AppUserRole.FLEET_OPERATOR, Permission.RESERVATION_CREATE),
                Arguments.of(AppUserRole.FLEET_OPERATOR, Permission.FIELD_REPORT),
                Arguments.of(AppUserRole.FIELD_TECHNICIAN, Permission.FLEET_READ),
                Arguments.of(AppUserRole.FIELD_TECHNICIAN, Permission.RESERVATION_VIEW),
                Arguments.of(AppUserRole.MUNICIPAL_ADMINISTRATOR, Permission.FLEET_READ),
                Arguments.of(AppUserRole.MUNICIPAL_ADMINISTRATOR, Permission.TICKET_MANAGE),
                Arguments.of(AppUserRole.CLIENT_MANAGER, Permission.FLEET_READ),
                Arguments.of(AppUserRole.PLATFORM_ADMIN, Permission.USER_MANAGE));
    }

    private static Stream<AppUserRole> roles() {
        return Arrays.stream(AppUserRole.values());
    }
}
