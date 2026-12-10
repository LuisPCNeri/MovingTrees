package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.MaintenanceDeadlineNotificationResponse;
import pt.ua.MovingTree.dtos.NotificationResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.services.MaintenanceNotificationQueryService;
import pt.ua.MovingTree.services.NotificationQueryService;

@RestController
@RequestMapping("/notifications")
public class NotificationsController {
    private final NotificationQueryService notificationQueryService;
    private final MaintenanceNotificationQueryService maintenanceNotificationQueryService;

    public NotificationsController(
            NotificationQueryService notificationQueryService,
            MaintenanceNotificationQueryService maintenanceNotificationQueryService) {
        this.notificationQueryService = notificationQueryService;
        this.maintenanceNotificationQueryService = maintenanceNotificationQueryService;
    }

    @GetMapping
    public PagedResponse<NotificationResponse> list(
            @RequestParam(defaultValue = "false") boolean unread,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notificationQueryService.listForCurrentUser(unread, page, size);
    }

    @GetMapping("/maintenance")
    public List<MaintenanceDeadlineNotificationResponse> maintenance() {
        return maintenanceNotificationQueryService.listForCurrentOperator();
    }
}
