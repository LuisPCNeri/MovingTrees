package pt.ua.MovingTree.services;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.MunicipalServiceAlert;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.NotificationRepository;

@Component
@Transactional
public class InAppMunicipalServiceHealthNotifier implements MunicipalServiceHealthNotifier {
    private static final String NOTIFICATION_TYPE = "SERVICE_HEALTH_ALERT";
    private final AppUserRepository userRepository;
    private final NotificationRepository notificationRepository;

    public InAppMunicipalServiceHealthNotifier(
            AppUserRepository userRepository, NotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    public void notifyAdministrators(MunicipalServiceAlert alert) {
        String reference = "/dashboard/alerts/" + alert.getId();
        for (var administrator : userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                alert.getMunicipality().getId(),
                AppUserRole.MUNICIPAL_ADMINISTRATOR,
                AppUserStatus.ACTIVE)) {
            notificationRepository.save(new pt.ua.MovingTree.entities.Notification(
                    administrator, NOTIFICATION_TYPE, reference));
        }
    }
}
