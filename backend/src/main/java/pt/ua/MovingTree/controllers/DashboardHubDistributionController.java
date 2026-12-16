package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.HubDistributionResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.DashboardReadService;

@RestController
@RequestMapping("/dashboard/hub-distribution")
public class DashboardHubDistributionController {
    private final DashboardReadService dashboardReadService;

    public DashboardHubDistributionController(DashboardReadService dashboardReadService) {
        this.dashboardReadService = dashboardReadService;
    }

    @GetMapping
    @RequiresPermission(Permission.DASHBOARD_VIEW)
    public List<HubDistributionResponse> hubDistribution(
            @RequestParam(required = false) Long hubId) {
        return dashboardReadService.hubDistribution(hubId);
    }
}
