package pt.ua.MovingTree.controllers;

import java.net.URI;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.AssignMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.dtos.MaintenanceTicketDetailsResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.services.MaintenanceTicketCreationService;
import pt.ua.MovingTree.services.MaintenanceTicketQueryService;
import pt.ua.MovingTree.services.MaintenanceTicketAssignmentService;

@RestController
@RequestMapping("/tickets")
public class TicketsController {
    private final MaintenanceTicketCreationService creationService;
    private final MaintenanceTicketQueryService queryService;
    private final MaintenanceTicketAssignmentService assignmentService;

    public TicketsController(
            MaintenanceTicketCreationService creationService,
            MaintenanceTicketQueryService queryService,
            MaintenanceTicketAssignmentService assignmentService) {
        this.creationService = creationService;
        this.queryService = queryService;
        this.assignmentService = assignmentService;
    }

    @GetMapping
    public PagedResponse<MaintenanceTicketResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) MaintenanceTicketStatus status,
            @RequestParam(required = false) MaintenanceTicketSeverity severity,
            @RequestParam(required = false) Long vehicleId,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) Boolean overdue) {
        return queryService.list(page, size, status, severity, vehicleId, assigneeId, overdue);
    }

    @GetMapping("/{id}")
    public MaintenanceTicketDetailsResponse getById(@PathVariable Long id) {
        return queryService.getById(id);
    }

    @PatchMapping("/{id}/assign")
    public MaintenanceTicketResponse assign(
            @PathVariable Long id, @Valid @RequestBody AssignMaintenanceTicketRequest request) {
        return assignmentService.assign(id, request);
    }

    @PostMapping
    public ResponseEntity<MaintenanceTicketResponse> create(
            @Valid @RequestBody CreateMaintenanceTicketRequest request) {
        MaintenanceTicketResponse created = creationService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }
}
