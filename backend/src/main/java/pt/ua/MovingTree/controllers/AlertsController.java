package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.OccupancyAlertResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.OccupancyAlertQueryService;

@RestController
@RequestMapping("/alerts")
public class AlertsController {
    private final OccupancyAlertQueryService occupancyAlertQueryService;

    public AlertsController(OccupancyAlertQueryService occupancyAlertQueryService) {
        this.occupancyAlertQueryService = occupancyAlertQueryService;
    }

    @GetMapping
    @RequiresPermission(Permission.OCCUPANCY_ALERT_VIEW)
    public PagedResponse<OccupancyAlertResponse> list(
            @RequestParam(required = false) Long hubId,
            @RequestParam(required = false) OccupancyLimitType type,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return occupancyAlertQueryService.list(hubId, type, active, page, size);
    }
}
