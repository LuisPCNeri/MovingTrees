package pt.ua.MovingTree.services;

import java.io.IOException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.TicketPhotoContent;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.exceptions.TicketPhotoNotFoundException;
import pt.ua.MovingTree.exceptions.TicketPhotoStorageException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerContext;

@Service
@Transactional(readOnly = true)
public class MaintenanceTicketPhotoQueryService {
    private final MaintenanceTicketRepository ticketRepository;
    private final AppUserRepository userRepository;
    private final CallerContext callerContext;
    private final TicketPhotoStorage photoStorage;

    public MaintenanceTicketPhotoQueryService(
            MaintenanceTicketRepository ticketRepository,
            AppUserRepository userRepository,
            CallerContext callerContext,
            TicketPhotoStorage photoStorage) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.callerContext = callerContext;
        this.photoStorage = photoStorage;
    }

    public TicketPhotoContent getPhoto(Long ticketId) {
        PhotoViewer viewer = requirePhotoViewer();
        MaintenanceTicket ticket = ticketRepository.findByIdAndMunicipality_Id(
                        ticketId, viewer.municipalityId())
                .orElseThrow(() -> new MaintenanceTicketNotFoundException(ticketId));
        if (!viewer.operator()) {
            requireAssignedTechnician(ticket, viewer.user());
        }
        if (ticket.getPhotoKey() == null) {
            throw new TicketPhotoNotFoundException(ticketId);
        }
        try {
            byte[] content = photoStorage.read(ticket.getPhotoKey())
                    .orElseThrow(() -> new TicketPhotoNotFoundException(ticketId));
            return new TicketPhotoContent(content, ticket.getPhotoContentType());
        } catch (IOException exception) {
            throw new TicketPhotoStorageException(exception);
        }
    }

    private PhotoViewer requirePhotoViewer() {
        AppUserRole role = callerContext.role();
        Long municipalityId = callerContext.municipalityId();
        Long userId = callerContext.userId();
        if (municipalityId == null || userId == null
                || (role != AppUserRole.FLEET_OPERATOR && role != AppUserRole.FIELD_TECHNICIAN)) {
            throw new ForbiddenOperationException("Only fleet operators or assigned technicians can view ticket photos");
        }
        AppUser caller = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .filter(user -> user.getStatus() == AppUserStatus.ACTIVE && user.getRole() == role)
                .orElseThrow(() -> new ForbiddenOperationException("Only active ticket staff can view ticket photos"));
        return new PhotoViewer(municipalityId, caller, role == AppUserRole.FLEET_OPERATOR);
    }

    private void requireAssignedTechnician(MaintenanceTicket ticket, AppUser technician) {
        if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(technician.getId())) {
            throw new ForbiddenOperationException("Technician is not assigned to this ticket");
        }
    }

    private record PhotoViewer(Long municipalityId, AppUser user, boolean operator) {
    }
}
