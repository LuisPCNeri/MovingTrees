package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.TechnicalMetricsResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.DashboardTechnicalService;

@RestController
@RequestMapping("/dashboard/technical")
public class DashboardTechnicalController {
    private final DashboardTechnicalService dashboardTechnicalService;

    public DashboardTechnicalController(DashboardTechnicalService dashboardTechnicalService) {
        this.dashboardTechnicalService = dashboardTechnicalService;
    }

    @GetMapping
    @RequiresPermission(Permission.DASHBOARD_VIEW)
    public TechnicalMetricsResponse current() {
        return dashboardTechnicalService.current();
    }
}
