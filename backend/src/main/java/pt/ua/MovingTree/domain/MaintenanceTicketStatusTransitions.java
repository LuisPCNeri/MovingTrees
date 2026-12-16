package pt.ua.MovingTree.domain;

import java.util.Map;
import java.util.Set;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public final class MaintenanceTicketStatusTransitions {
    private static final Map<MaintenanceTicketStatus, Set<MaintenanceTicketStatus>> ALLOWED = Map.of(
            MaintenanceTicketStatus.OPEN, Set.of(MaintenanceTicketStatus.IN_PROGRESS),
            MaintenanceTicketStatus.IN_PROGRESS, Set.of(MaintenanceTicketStatus.RESOLVED),
            MaintenanceTicketStatus.RESOLVED, Set.of(MaintenanceTicketStatus.CLOSED),
            MaintenanceTicketStatus.CLOSED, Set.of());

    private MaintenanceTicketStatusTransitions() {
    }

    public static boolean canTransition(
            MaintenanceTicketStatus current, MaintenanceTicketStatus requested) {
        return ALLOWED.getOrDefault(current, Set.of()).contains(requested);
    }
}
