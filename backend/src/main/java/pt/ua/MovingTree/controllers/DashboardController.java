package pt.ua.MovingTree.controllers;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.DashboardKpisResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.DashboardReadService;

@RestController
@RequestMapping("/dashboard")
public class DashboardController {
    private final DashboardReadService dashboardReadService;

    public DashboardController(DashboardReadService dashboardReadService) {
        this.dashboardReadService = dashboardReadService;
    }

    @GetMapping("/kpis")
    @RequiresPermission(Permission.DASHBOARD_VIEW)
    public DashboardKpisResponse kpis(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Long hubId) {
        return dashboardReadService.kpis(from, to, hubId);
    }

}
