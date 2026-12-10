package pt.ua.MovingTree.services;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.TechnicianTicketResponse;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class TechnicianTicketQueryService {
    private static final Comparator<MaintenanceTicket> TECHNICIAN_TICKET_ORDER =
            Comparator.comparingInt((MaintenanceTicket ticket) -> severityRank(ticket.getSeverity()))
                    .reversed()
                    .thenComparing(MaintenanceTicket::getDeadline)
                    .thenComparing(MaintenanceTicket::getId);

    private final MaintenanceTicketRepository ticketRepository;
    private final CallerGuard callerGuard;

    public TechnicianTicketQueryService(
            MaintenanceTicketRepository ticketRepository, CallerGuard callerGuard) {
        this.ticketRepository = ticketRepository;
        this.callerGuard = callerGuard;
    }

    public List<TechnicianTicketResponse> listMyTickets() {
        CallerGuard.CallerIdentity caller = callerGuard.requireFieldTechnician();
        return ticketRepository.findAllByAssignee_IdAndMunicipality_IdAndStatusNot(
                        caller.userId(), caller.municipalityId(), MaintenanceTicketStatus.CLOSED)
                .stream()
                .filter(ticket -> ticket.getStatus() != MaintenanceTicketStatus.CLOSED)
                .sorted(TECHNICIAN_TICKET_ORDER)
                .map(TechnicianTicketResponse::from)
                .toList();
    }

    private static int severityRank(MaintenanceTicketSeverity severity) {
        return switch (severity) {
            case LOW -> 0;
            case MEDIUM -> 1;
            case HIGH -> 2;
            case CRITICAL -> 3;
        };
    }
}
