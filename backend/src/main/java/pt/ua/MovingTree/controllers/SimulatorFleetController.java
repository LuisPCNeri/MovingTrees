package pt.ua.MovingTree.controllers;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.SimulatorFleetResponse;
import pt.ua.MovingTree.security.SimulatorApiKeyGuard;
import pt.ua.MovingTree.services.SimulatorFleetQueryService;

@RestController
@RequestMapping("/internal/simulator")
public class SimulatorFleetController {
    private final SimulatorApiKeyGuard apiKeyGuard;
    private final SimulatorFleetQueryService fleetQueryService;

    public SimulatorFleetController(
            SimulatorApiKeyGuard apiKeyGuard,
            SimulatorFleetQueryService fleetQueryService) {
        this.apiKeyGuard = apiKeyGuard;
        this.fleetQueryService = fleetQueryService;
    }

    @GetMapping("/fleet")
    public SimulatorFleetResponse fleet(
            @RequestHeader(name = "X-Simulator-Api-Key", required = false) String apiKey) {
        apiKeyGuard.requireValid(apiKey);
        return fleetQueryService.snapshot();
    }
}
