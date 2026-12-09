package pt.ua.MovingTree.controllers;

import java.net.URI;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.services.MaintenanceTicketCreationService;

@RestController
@RequestMapping("/tickets")
public class TicketsController {
    private final MaintenanceTicketCreationService creationService;

    public TicketsController(MaintenanceTicketCreationService creationService) {
        this.creationService = creationService;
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
