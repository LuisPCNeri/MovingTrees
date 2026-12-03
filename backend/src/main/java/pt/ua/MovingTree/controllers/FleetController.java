package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.FleetSummaryResponse;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.services.FleetSummaryService;

@RestController
@RequestMapping("/fleet")
public class FleetController {
    private final FleetSummaryService fleetSummaryService;

    public FleetController(FleetSummaryService fleetSummaryService) {
        this.fleetSummaryService = fleetSummaryService;
    }

    @GetMapping("/summary")
    public FleetSummaryResponse summary(
            @RequestParam(required = false) Long hubId,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) Boolean active) {
        return fleetSummaryService.summary(hubId, status, active);
    }
}
