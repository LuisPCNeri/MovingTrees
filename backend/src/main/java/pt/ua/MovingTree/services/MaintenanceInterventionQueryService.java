package pt.ua.MovingTree.services;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerContext;

@Service
@Transactional(readOnly = true)
public class MaintenanceInterventionQueryService {
    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketInterventionRepository interventionRepository;
    private final AppUserRepository userRepository;
    private final CallerContext callerContext;

    public MaintenanceInterventionQueryService(
            MaintenanceTicketRepository ticketRepository,
            MaintenanceTicketInterventionRepository interventionRepository,
            AppUserRepository userRepository,
            CallerContext callerContext) {
        this.ticketRepository = ticketRepository;
        this.interventionRepository = interventionRepository;
        this.userRepository = userRepository;
        this.callerContext = callerContext;
    }

    public List<MaintenanceInterventionResponse> list(Long ticketId) {
        Viewer viewer = requireViewer();
        MaintenanceTicket ticket = ticketRepository.findByIdAndMunicipality_Id(
                        ticketId, viewer.municipalityId())
                .orElseThrow(() -> new MaintenanceTicketNotFoundException(ticketId));
        if (!viewer.operator()) {
            requireAssignedTechnician(ticket, viewer.user());
        }
        return interventionRepository.findByTicket_IdOrderByPerformedAtAscIdAsc(ticketId).stream()
                .map(MaintenanceInterventionResponse::from)
                .sorted(Comparator
                        .comparing(MaintenanceInterventionResponse::performedAt)
                        .thenComparing(MaintenanceInterventionResponse::id))
                .toList();
    }

    private Viewer requireViewer() {
        AppUserRole role = callerContext.role();
        Long municipalityId = callerContext.municipalityId();
        Long userId = callerContext.userId();
        if (municipalityId == null || userId == null
                || (role != AppUserRole.FLEET_OPERATOR && role != AppUserRole.FIELD_TECHNICIAN)) {
            throw new ForbiddenOperationException(
                    "Only fleet operators or assigned technicians can view ticket interventions");
        }
        AppUser caller = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .filter(user -> user.getStatus() == AppUserStatus.ACTIVE && user.getRole() == role)
                .orElseThrow(() -> new ForbiddenOperationException(
                        "Only active ticket staff can view ticket interventions"));
        return new Viewer(municipalityId, caller, role == AppUserRole.FLEET_OPERATOR);
    }

    private void requireAssignedTechnician(MaintenanceTicket ticket, AppUser technician) {
        if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(technician.getId())) {
            throw new ForbiddenOperationException("Technician is not assigned to this ticket");
        }
    }

    private record Viewer(Long municipalityId, AppUser user, boolean operator) {
    }
}
