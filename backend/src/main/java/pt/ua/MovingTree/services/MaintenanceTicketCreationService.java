package pt.ua.MovingTree.services;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketType;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidMaintenanceTicketException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerContext;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class MaintenanceTicketCreationService {
    private final MaintenanceTicketRepository ticketRepository;
    private final VehicleRepository vehicleRepository;
    private final AppUserRepository userRepository;
    private final MaintenanceDeadlineService deadlineService;
    private final MaintenanceTicketHistoryService historyService;
    private final CallerGuard callerGuard;
    private final CallerContext callerContext;
    private final EntityManager entityManager;

    public MaintenanceTicketCreationService(
            MaintenanceTicketRepository ticketRepository,
            VehicleRepository vehicleRepository,
            AppUserRepository userRepository,
            MaintenanceDeadlineService deadlineService,
            MaintenanceTicketHistoryService historyService,
            CallerGuard callerGuard,
            CallerContext callerContext,
            EntityManager entityManager) {
        this.ticketRepository = ticketRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.deadlineService = deadlineService;
        this.historyService = historyService;
        this.callerGuard = callerGuard;
        this.callerContext = callerContext;
        this.entityManager = entityManager;
    }

    public MaintenanceTicketResponse create(CreateMaintenanceTicketRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        AppUser actor = requireActiveOperator(municipalityId);
        String type = MaintenanceTicketType.fromCode(request.type())
                .map(MaintenanceTicketType::code)
                .orElseThrow(() -> new InvalidMaintenanceTicketException("Unsupported maintenance fault type"));
        var vehicle = vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(
                        request.vehicleId(), municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(request.vehicleId()));

        MaintenanceTicket ticket = new MaintenanceTicket(
                vehicle,
                type,
                request.severity(),
                deadlineService.deadlineFor(municipalityId, request.severity()),
                MaintenanceTicketSource.MANUAL);
        MaintenanceTicket saved = ticketRepository.saveAndFlush(ticket);
        entityManager.refresh(saved);
        historyService.record(
                saved,
                MaintenanceTicketEventType.CREATED,
                actor,
                null,
                MaintenanceTicketStatus.OPEN,
                null,
                null);
        return MaintenanceTicketResponse.from(saved);
    }

    private AppUser requireActiveOperator(Long municipalityId) {
        Long callerId = callerContext.userId();
        if (callerId == null) {
            throw new ForbiddenOperationException("Fleet operator session has no user identity");
        }
        AppUser actor = userRepository.findByMunicipality_IdAndId(municipalityId, callerId)
                .orElseThrow(() -> new ForbiddenOperationException("Fleet operator is not in this municipality"));
        if (actor.getRole() != AppUserRole.FLEET_OPERATOR || actor.getStatus() != AppUserStatus.ACTIVE) {
            throw new ForbiddenOperationException("Only active fleet operators can create maintenance tickets");
        }
        return actor;
    }
}
