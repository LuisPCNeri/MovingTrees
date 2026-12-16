package pt.ua.MovingTree.controllers;

import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.CreateReservationRequest;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.dtos.ReservationStatusHistoryResponse;
import pt.ua.MovingTree.dtos.StartImmediateReservationRequest;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.ReservationCancellationService;
import pt.ua.MovingTree.services.ReservationCreationService;
import pt.ua.MovingTree.services.ReservationQueryService;
import pt.ua.MovingTree.services.ReservationStatusHistoryService;

@RestController
@RequestMapping("/reservations")
public class ReservationsController {
    private final ReservationCreationService creationService;
    private final ReservationCancellationService cancellationService;
    private final ReservationQueryService reservationQueryService;
    private final ReservationStatusHistoryService statusHistoryService;

    public ReservationsController(
            ReservationCreationService creationService,
            ReservationCancellationService cancellationService,
            ReservationQueryService reservationQueryService,
            ReservationStatusHistoryService statusHistoryService) {
        this.creationService = creationService;
        this.cancellationService = cancellationService;
        this.reservationQueryService = reservationQueryService;
        this.statusHistoryService = statusHistoryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.RESERVATION_CREATE)
    public ReservationResponse create(@Valid @RequestBody CreateReservationRequest request) {
        return creationService.create(request);
    }

    @PostMapping("/immediate")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.RESERVATION_CREATE)
    public ReservationResponse startImmediate(@Valid @RequestBody StartImmediateReservationRequest request) {
        return creationService.startImmediate(request);
    }

    @GetMapping
    @RequiresPermission(Permission.RESERVATION_VIEW)
    public PagedResponse<ReservationResponse> listMine(
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reservationQueryService.listMine(status, from, to, page, size);
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.RESERVATION_VIEW)
    public ReservationResponse getById(@PathVariable Long id) {
        return reservationQueryService.getById(id);
    }

    @GetMapping("/{id}/history")
    @RequiresPermission(Permission.RESERVATION_VIEW)
    public PagedResponse<ReservationStatusHistoryResponse> history(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return statusHistoryService.list(id, page, size);
    }

    @PostMapping("/{id}/cancel")
    @RequiresPermission(Permission.RESERVATION_CANCEL)
    public ReservationResponse cancel(@PathVariable Long id) {
        return cancellationService.cancel(id);
    }
}
