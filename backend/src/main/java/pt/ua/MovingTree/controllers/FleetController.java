package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.FleetSummaryResponse;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.FleetSummaryService;
import pt.ua.MovingTree.services.telemetry.LiveFleetService;

@RestController
@RequestMapping("/fleet")
public class FleetController {
    private final FleetSummaryService fleetSummaryService;
    private final LiveFleetService liveFleetService;

    public FleetController(FleetSummaryService fleetSummaryService, LiveFleetService liveFleetService) {
        this.fleetSummaryService = fleetSummaryService;
        this.liveFleetService = liveFleetService;
    }

    @GetMapping("/live")
    @RequiresPermission(Permission.FLEET_READ)
    public List<LiveVehicleResponse> live() {
        return liveFleetService.liveFleet();
    }

    @GetMapping("/summary")
    @RequiresPermission(Permission.FLEET_READ)
    public FleetSummaryResponse summary(
            @RequestParam(required = false) Long hubId,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) Boolean active) {
        return fleetSummaryService.summary(hubId, status, active);
    }
}
