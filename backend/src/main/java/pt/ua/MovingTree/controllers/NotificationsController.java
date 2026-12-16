package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.MaintenanceDeadlineNotificationResponse;
import pt.ua.MovingTree.dtos.NotificationResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.MaintenanceNotificationQueryService;
import pt.ua.MovingTree.services.NotificationQueryService;
import pt.ua.MovingTree.services.NotificationReadService;

@RestController
@RequestMapping("/notifications")
public class NotificationsController {
    private final NotificationQueryService notificationQueryService;
    private final NotificationReadService notificationReadService;
    private final MaintenanceNotificationQueryService maintenanceNotificationQueryService;

    public NotificationsController(
            NotificationQueryService notificationQueryService,
            NotificationReadService notificationReadService,
            MaintenanceNotificationQueryService maintenanceNotificationQueryService) {
        this.notificationQueryService = notificationQueryService;
        this.notificationReadService = notificationReadService;
        this.maintenanceNotificationQueryService = maintenanceNotificationQueryService;
    }

    @GetMapping
    @RequiresPermission(Permission.NOTIFICATION_VIEW)
    public PagedResponse<NotificationResponse> list(
            @RequestParam(defaultValue = "false") boolean unread,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notificationQueryService.listForCurrentUser(unread, page, size);
    }

    @PatchMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequiresPermission(Permission.NOTIFICATION_MANAGE)
    public void markRead(@PathVariable Long id) {
        notificationReadService.markRead(id);
    }

    @GetMapping("/maintenance")
    @RequiresPermission(Permission.MAINTENANCE_NOTIFICATION)
    public List<MaintenanceDeadlineNotificationResponse> maintenance() {
        return maintenanceNotificationQueryService.listForCurrentOperator();
    }
}
