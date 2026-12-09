package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.MaintenanceDeadlineNotificationResponse;
import pt.ua.MovingTree.services.MaintenanceNotificationQueryService;

@RestController
@RequestMapping("/notifications")
public class MaintenanceNotificationsController {
    private final MaintenanceNotificationQueryService queryService;

    public MaintenanceNotificationsController(MaintenanceNotificationQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public List<MaintenanceDeadlineNotificationResponse> list() {
        return queryService.listForCurrentOperator();
    }
}
