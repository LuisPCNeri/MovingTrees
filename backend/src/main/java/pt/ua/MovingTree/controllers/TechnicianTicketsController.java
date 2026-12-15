package pt.ua.MovingTree.controllers;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.MovingTree.dtos.TechnicianTicketResponse;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.TechnicianTicketQueryService;

@RestController
@RequestMapping("/technician/tickets")
public class TechnicianTicketsController {
    private final TechnicianTicketQueryService queryService;

    public TechnicianTicketsController(TechnicianTicketQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @RequiresPermission(Permission.MAINTENANCE_QUEUE)
    public List<TechnicianTicketResponse> list() {
        return queryService.listMyTickets();
    }
}
