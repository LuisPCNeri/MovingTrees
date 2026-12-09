package pt.ua.MovingTree.services;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.MaintenanceDeadlineNotificationResponse;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineNotificationRepository;

@Service
@Transactional(readOnly = true)
public class MaintenanceNotificationQueryService {
    private final MaintenanceDeadlineNotificationRepository notificationRepository;
    private final MaintenanceTicketOperatorAccessService operatorAccessService;

    public MaintenanceNotificationQueryService(
            MaintenanceDeadlineNotificationRepository notificationRepository,
            MaintenanceTicketOperatorAccessService operatorAccessService) {
        this.notificationRepository = notificationRepository;
        this.operatorAccessService = operatorAccessService;
    }

    public List<MaintenanceDeadlineNotificationResponse> listForCurrentOperator() {
        var caller = operatorAccessService.requireOperator();
        return notificationRepository.findForRecipient(caller.municipalityId(), caller.user().getId())
                .stream()
                .map(MaintenanceDeadlineNotificationResponse::from)
                .toList();
    }
}
