package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.AssignMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.exceptions.TechnicianNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;

@Service
@Transactional
public class MaintenanceTicketAssignmentService {
    private final MaintenanceTicketRepository ticketRepository;
    private final AppUserRepository userRepository;
    private final MaintenanceTicketHistoryService historyService;
    private final MaintenanceTicketOperatorAccessService operatorAccessService;

    public MaintenanceTicketAssignmentService(
            MaintenanceTicketRepository ticketRepository,
            AppUserRepository userRepository,
            MaintenanceTicketHistoryService historyService,
            MaintenanceTicketOperatorAccessService operatorAccessService) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.historyService = historyService;
        this.operatorAccessService = operatorAccessService;
    }

    public MaintenanceTicketResponse assign(Long ticketId, AssignMaintenanceTicketRequest request) {
        MaintenanceTicketOperatorAccessService.Operator caller = operatorAccessService.requireOperator();
        MaintenanceTicket ticket = ticketRepository.findByIdAndMunicipality_Id(ticketId, caller.municipalityId())
                .orElseThrow(() -> new MaintenanceTicketNotFoundException(ticketId));
        if (ticket.getStatus() == MaintenanceTicketStatus.CLOSED) {
            throw new MaintenanceTicketConflictException("Closed maintenance tickets cannot be assigned");
        }
        AppUser technician = userRepository.findByMunicipality_IdAndId(
                        caller.municipalityId(), request.technicianId())
                .filter(user -> user.getRole() == AppUserRole.FIELD_TECHNICIAN
                        && user.getStatus() == AppUserStatus.ACTIVE)
                .orElseThrow(() -> new TechnicianNotFoundException(request.technicianId()));

        AppUser previousAssignee = ticket.getAssignee();
        ticket.assign(technician);
        MaintenanceTicket saved = ticketRepository.save(ticket);
        historyService.record(
                saved,
                MaintenanceTicketEventType.ASSIGNED,
                caller.user(),
                null,
                null,
                previousAssignee,
                technician);
        return MaintenanceTicketResponse.from(saved);
    }
}
