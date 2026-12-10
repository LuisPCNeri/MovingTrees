package pt.ua.MovingTree.services;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.FaultHandler;
import pt.ua.MovingTree.domain.MaintenanceTicketStatusTransitions;
import pt.ua.MovingTree.dtos.AdvanceMaintenanceTicketStatusRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerContext;

@Service
@Transactional
public class MaintenanceTicketStatusService {
    private final MaintenanceTicketRepository ticketRepository;
    private final AppUserRepository userRepository;
    private final MaintenanceTicketHistoryService historyService;
    private final MaintenanceTicketOperatorAccessService operatorAccessService;
    private final VehicleLifecycleService vehicleLifecycleService;
    private final FaultHandler faultHandler;
    private final AvailabilityRecomputationService availabilityRecomputationService;
    private final CallerContext callerContext;
    private final Clock clock;

    public MaintenanceTicketStatusService(
            MaintenanceTicketRepository ticketRepository,
            AppUserRepository userRepository,
            MaintenanceTicketHistoryService historyService,
            MaintenanceTicketOperatorAccessService operatorAccessService,
            VehicleLifecycleService vehicleLifecycleService,
            FaultHandler faultHandler,
            AvailabilityRecomputationService availabilityRecomputationService,
            CallerContext callerContext,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.historyService = historyService;
        this.operatorAccessService = operatorAccessService;
        this.vehicleLifecycleService = vehicleLifecycleService;
        this.faultHandler = faultHandler;
        this.availabilityRecomputationService = availabilityRecomputationService;
        this.callerContext = callerContext;
        this.clock = clock;
    }

    public MaintenanceTicketResponse advance(Long ticketId, AdvanceMaintenanceTicketStatusRequest request) {
        AppUserRole callerRole = callerContext.role();
        MaintenanceTicketOperatorAccessService.Operator operator = callerRole == AppUserRole.FLEET_OPERATOR
                ? operatorAccessService.requireOperator()
                : null;
        Long municipalityId = operator == null ? callerContext.municipalityId() : operator.municipalityId();
        if (municipalityId == null
                || (callerRole != AppUserRole.FLEET_OPERATOR && callerRole != AppUserRole.FIELD_TECHNICIAN)) {
            throw new ForbiddenOperationException("Only fleet operators or assigned technicians can update tickets");
        }

        MaintenanceTicket ticket = ticketRepository.findByIdAndMunicipality_Id(ticketId, municipalityId)
                .orElseThrow(() -> new MaintenanceTicketNotFoundException(ticketId));
        AppUser actor = operator == null ? requireAssignedTechnician(ticket, municipalityId) : operator.user();
        if (!MaintenanceTicketStatusTransitions.canTransition(ticket.getStatus(), request.status())) {
            throw new MaintenanceTicketConflictException(
                    "Ticket cannot move from " + ticket.getStatus() + " to " + request.status());
        }

        var previousStatus = ticket.getStatus();
        ticket.advanceTo(request.status(), clock.instant());
        MaintenanceTicket saved = ticketRepository.save(ticket);
        historyService.record(
                saved,
                MaintenanceTicketEventType.STATUS_CHANGED,
                actor,
                previousStatus,
                request.status(),
                null,
                null);
        if (request.status() == MaintenanceTicketStatus.CLOSED) {
            clearFaultAndRecomputeAvailability(saved);
        }
        return MaintenanceTicketResponse.from(saved);
    }

    private void clearFaultAndRecomputeAvailability(MaintenanceTicket ticket) {
        Vehicle vehicle = ticket.getVehicle();
        if (!ticketRepository.existsByVehicle_IdAndStatusNot(
                vehicle.getId(), MaintenanceTicketStatus.CLOSED)) {
            faultHandler.clearFault(vehicle);
        }
        availabilityRecomputationService.recompute(vehicle, "Maintenance ticket closed");
        if (vehicle.isActive()
                && availabilityRecomputationService.findBlockers(vehicle).isEmpty()) {
            vehicleLifecycleService.restoreAvailability(vehicle, "Maintenance ticket closed");
        }
    }

    private AppUser requireAssignedTechnician(MaintenanceTicket ticket, Long municipalityId) {
        Long userId = callerContext.userId();
        if (userId == null) {
            throw new ForbiddenOperationException("Technician session has no user identity");
        }
        AppUser technician = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .filter(user -> user.getRole() == AppUserRole.FIELD_TECHNICIAN
                        && user.getStatus() == AppUserStatus.ACTIVE)
                .orElseThrow(() -> new ForbiddenOperationException("Only active technicians can update tickets"));
        if (ticket.getAssignee() == null || !ticket.getAssignee().getId().equals(userId)) {
            throw new ForbiddenOperationException("Technician is not assigned to this ticket");
        }
        return technician;
    }
}
