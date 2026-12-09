package pt.ua.MovingTree.services;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineNotificationRepository;

@Component
@Transactional
public class InAppAutomaticTicketCreatedNotifier implements AutomaticTicketCreatedNotifier {
    private final AppUserRepository userRepository;
    private final MaintenanceDeadlineNotificationRepository notificationRepository;

    public InAppAutomaticTicketCreatedNotifier(
            AppUserRepository userRepository,
            MaintenanceDeadlineNotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    public void notifyOperators(MaintenanceTicket ticket) {
        for (AppUser operator : userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                ticket.getMunicipality().getId(), AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE)) {
            String message = "Automatic maintenance ticket #" + ticket.getId()
                    + " created for " + ticket.getVehicle().getUniqueSerial()
                    + ": " + ticket.getType() + " (" + ticket.getSeverity() + ")";
            notificationRepository.insertIfAbsent(
                    ticket.getMunicipality().getId(),
                    ticket.getId(),
                    operator.getId(),
                    MaintenanceDeadlineNotificationType.TICKET_CREATED.name(),
                    message,
                    0);
        }
    }
}
