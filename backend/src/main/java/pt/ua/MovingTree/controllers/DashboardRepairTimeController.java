package pt.ua.MovingTree.controllers;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.RepairTimeResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.DashboardReadService;

@RestController
@RequestMapping("/dashboard/repair-time")
public class DashboardRepairTimeController {
    private final DashboardReadService dashboardReadService;

    public DashboardRepairTimeController(DashboardReadService dashboardReadService) {
        this.dashboardReadService = dashboardReadService;
    }

    @GetMapping
    @RequiresPermission(Permission.DASHBOARD_VIEW)
    public RepairTimeResponse repairTime(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Long hubId) {
        return dashboardReadService.repairTime(from, to, hubId);
    }
}
