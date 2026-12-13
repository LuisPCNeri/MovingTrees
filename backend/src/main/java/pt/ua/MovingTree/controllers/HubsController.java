package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import pt.ua.MovingTree.dtos.BookableVehicleResponse;
import pt.ua.MovingTree.dtos.CreateHubRequest;
import pt.ua.MovingTree.dtos.HubDetailsResponse;
import pt.ua.MovingTree.dtos.HubOccupancyOverviewResponse;
import pt.ua.MovingTree.dtos.HubResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.HubBookableVehiclesService;
import pt.ua.MovingTree.services.HubService;

@RestController
@RequestMapping("/hubs")
public class HubsController {
    private final HubService hubService;
    private final HubBookableVehiclesService hubBookableVehiclesService;

    public HubsController(
            HubService hubService,
            HubBookableVehiclesService hubBookableVehiclesService) {
        this.hubService = hubService;
        this.hubBookableVehiclesService = hubBookableVehiclesService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.HUB_MANAGE)
    public HubResponse register(@Valid @RequestBody CreateHubRequest request) {
        return hubService.register(request);
    }

    @GetMapping
    @RequiresPermission(Permission.HUB_LIST)
    public List<HubResponse> list() {
        return hubService.list();
    }

    @GetMapping("/overview")
    @RequiresPermission(Permission.HUB_VIEW)
    public List<HubOccupancyOverviewResponse> overview() {
        return hubService.overview();
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.HUB_VIEW)
    public HubDetailsResponse getById(@PathVariable Long id) {
        return hubService.getById(id);
    }

    @GetMapping("/{hubId}/vehicles")
    @RequiresPermission(Permission.HUB_BROWSE_VEHICLES)
    public List<BookableVehicleResponse> listAvailableVehicles(
            @PathVariable Long hubId,
            @RequestParam(required = false) Long typeId,
            @RequestParam(required = false) Integer minLoad,
            @RequestParam(required = false) Integer minAutonomy) {
        return hubBookableVehiclesService.browseAvailableVehicles(hubId, typeId, minLoad, minAutonomy);
    }

    @PutMapping("/{id}")
    @RequiresPermission(Permission.HUB_MANAGE)
    public HubResponse update(
            @PathVariable Long id,
            @Valid @RequestBody CreateHubRequest request) {
        return hubService.update(id, request);
    }
}
