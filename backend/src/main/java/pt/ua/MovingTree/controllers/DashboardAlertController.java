package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.DashboardAlertDetailsResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.DashboardAlertQueryService;

@RestController
@RequestMapping("/dashboard/alerts")
public class DashboardAlertController {
    private final DashboardAlertQueryService dashboardAlertQueryService;

    public DashboardAlertController(DashboardAlertQueryService dashboardAlertQueryService) {
        this.dashboardAlertQueryService = dashboardAlertQueryService;
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.DASHBOARD_VIEW)
    public DashboardAlertDetailsResponse get(@PathVariable Long id) {
        return dashboardAlertQueryService.get(id);
    }
}
