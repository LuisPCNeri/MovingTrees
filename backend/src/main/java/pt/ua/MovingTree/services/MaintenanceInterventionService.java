package pt.ua.MovingTree.services;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.dtos.RecordMaintenanceInterventionRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketIntervention;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidMaintenanceTicketException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class MaintenanceInterventionService {
    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketInterventionRepository interventionRepository;
    private final AppUserRepository userRepository;
    private final CallerGuard callerGuard;
    private final Clock clock;

    public MaintenanceInterventionService(
            MaintenanceTicketRepository ticketRepository,
            MaintenanceTicketInterventionRepository interventionRepository,
            AppUserRepository userRepository,
            CallerGuard callerGuard,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.interventionRepository = interventionRepository;
        this.userRepository = userRepository;
        this.callerGuard = callerGuard;
        this.clock = clock;
    }

    public MaintenanceInterventionResponse record(
            Long ticketId, RecordMaintenanceInterventionRequest request) {
        CallerGuard.CallerIdentity caller = callerGuard.requireFieldTechnician();
        AppUser technician = requireActiveTechnician(caller);
        MaintenanceTicket ticket = ticketRepository
                .findByIdAndMunicipality_Id(ticketId, caller.municipalityId())
                .orElseThrow(() -> new MaintenanceTicketNotFoundException(ticketId));
        requireAssignedTechnician(ticket, technician.getId());
        if (ticket.getStatus() == MaintenanceTicketStatus.CLOSED) {
            throw new MaintenanceTicketConflictException(
                    "Closed maintenance tickets cannot receive interventions");
        }
        String notes = normalizeNotes(request);
        MaintenanceTicketIntervention intervention = interventionRepository.save(
                new MaintenanceTicketIntervention(
                        ticket, request.type(), notes, technician, clock.instant()));
        return MaintenanceInterventionResponse.from(intervention);
    }

    private AppUser requireActiveTechnician(CallerGuard.CallerIdentity caller) {
        return userRepository.findByMunicipality_IdAndId(caller.municipalityId(), caller.userId())
                .filter(user -> user.getRole() == AppUserRole.FIELD_TECHNICIAN
                        && user.getStatus() == AppUserStatus.ACTIVE)
                .orElseThrow(() -> new ForbiddenOperationException(
                        "Only active technicians can record interventions"));
    }

    private void requireAssignedTechnician(MaintenanceTicket ticket, Long technicianId) {
        if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(technicianId)) {
            throw new ForbiddenOperationException("Technician is not assigned to this ticket");
        }
    }

    private String normalizeNotes(RecordMaintenanceInterventionRequest request) {
        if (request.type() == MaintenanceInterventionType.REPAIR
                && (request.notes() == null || request.notes().isBlank())) {
            throw new InvalidMaintenanceTicketException(
                    "Notes are required for a repair intervention");
        }
        return request.notes() == null || request.notes().isBlank() ? null : request.notes().trim();
    }
}
