package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineNotificationRepository;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineTicketRepository;

@Service
public class MaintenanceDeadlineMonitor {
    public static final Duration APPROACHING_WINDOW = Duration.ofHours(24);

    private final MaintenanceDeadlineTicketRepository ticketRepository;
    private final AppUserRepository userRepository;
    private final MaintenanceDeadlineNotificationRepository notificationRepository;
    private final MaintenanceDeadlineNotifier notifier;
    private final Clock clock;

    public MaintenanceDeadlineMonitor(
            MaintenanceDeadlineTicketRepository ticketRepository,
            AppUserRepository userRepository,
            MaintenanceDeadlineNotificationRepository notificationRepository,
            MaintenanceDeadlineNotifier notifier,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${maintenance.deadline-monitor.fixed-delay-ms:60000}")
    @Transactional
    public void checkDeadlines() {
        notifyDeadlineRisks(clock.instant());
    }

    @Transactional
    public void notifyDeadlineRisks(Instant now) {
        List<MaintenanceTicket> tickets = ticketRepository
                .findByStatusNotAndDeadlineLessThanEqualOrderByDeadlineAscIdAsc(
                        MaintenanceTicketStatus.CLOSED, now.plus(APPROACHING_WINDOW));
        for (MaintenanceTicket ticket : tickets) {
            if (ticket.getStatus() == MaintenanceTicketStatus.CLOSED) {
                continue;
            }
            Duration remaining = Duration.between(now, ticket.getDeadline());
            MaintenanceDeadlineNotificationType type = remaining.isNegative() || remaining.isZero()
                    ? MaintenanceDeadlineNotificationType.OVERDUE
                    : MaintenanceDeadlineNotificationType.APPROACHING;
            for (AppUser operator : userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                    ticket.getMunicipality().getId(), AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE)) {
                if (!notificationRepository.existsByTicket_IdAndRecipient_IdAndType(
                        ticket.getId(), operator.getId(), type)) {
                    notifier.notify(operator, ticket, type, remaining);
                }
            }
        }
    }
}
