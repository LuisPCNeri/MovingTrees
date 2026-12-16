package pt.ua.MovingTree.services;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.NotificationService;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Notification;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.NotificationRepository;

@Component
@Transactional
public class InAppNotificationService implements NotificationService {
    private final AppUserRepository userRepository;
    private final NotificationRepository notificationRepository;

    public InAppNotificationService(
            AppUserRepository userRepository, NotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    public void notifyOperators(Vehicle vehicle, String notificationType, String reference) {
        for (AppUser operator : userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                vehicle.getMunicipality().getId(), AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE)) {
            notificationRepository.save(new Notification(operator, notificationType, reference));
        }
    }
}
