package pt.ua.MovingTree.controllers;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import pt.ua.MovingTree.dtos.StartTripRequest;
import pt.ua.MovingTree.dtos.EndTripRequest;
import pt.ua.MovingTree.dtos.TripDetailsResponse;
import pt.ua.MovingTree.services.TripLifecycleService;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.TripChargesResponse;
import pt.ua.MovingTree.dtos.TripResponse;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.TripService;

@RestController
@RequestMapping("/trips")
public class TripsController {
    private final TripService tripService;
    private final TripLifecycleService lifecycleService;

    public TripsController(TripService tripService, TripLifecycleService lifecycleService) {
        this.tripService = tripService;
        this.lifecycleService = lifecycleService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.TRIP_MANAGE)
    public TripDetailsResponse start(@Valid @RequestBody StartTripRequest request) {
        return lifecycleService.start(request);
    }

    @PostMapping("/{id}/end")
    @RequiresPermission(Permission.TRIP_MANAGE)
    public TripDetailsResponse end(@PathVariable Long id, @Valid @RequestBody EndTripRequest request) {
        return lifecycleService.end(id, request);
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.TRIP_VIEW)
    public TripDetailsResponse get(@PathVariable Long id) {
        return lifecycleService.get(id);
    }
    @GetMapping
    @RequiresPermission(Permission.TRIP_LIST)
    public PagedResponse<TripResponse> listMine(
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Long hubId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return tripService.listMine(status, from, to, hubId, page, size);
    }

    @GetMapping("/{id}/charges")
    @RequiresPermission(Permission.TRIP_CHARGES)
    public TripChargesResponse charges(@PathVariable Long id) {
        return tripService.getCharges(id);
    }
}
