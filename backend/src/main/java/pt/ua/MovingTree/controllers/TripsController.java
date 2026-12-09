package pt.ua.MovingTree.controllers;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.TripChargesResponse;
import pt.ua.MovingTree.dtos.TripResponse;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.services.TripService;

@RestController
@RequestMapping("/trips")
public class TripsController {
    private final TripService tripService;

    public TripsController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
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
    public TripChargesResponse charges(@PathVariable Long id) {
        return tripService.getCharges(id);
    }
}
