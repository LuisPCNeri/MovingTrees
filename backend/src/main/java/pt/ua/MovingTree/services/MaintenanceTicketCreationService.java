package pt.ua.MovingTree.services;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketType;
import pt.ua.MovingTree.exceptions.InvalidMaintenanceTicketException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;

@Service
@Transactional
public class MaintenanceTicketCreationService {
    private final MaintenanceTicketRepository ticketRepository;
    private final VehicleRepository vehicleRepository;
    private final MaintenanceDeadlineService deadlineService;
    private final MaintenanceTicketHistoryService historyService;
    private final MaintenanceTicketOperatorAccessService operatorAccessService;
    private final EntityManager entityManager;

    public MaintenanceTicketCreationService(
            MaintenanceTicketRepository ticketRepository,
            VehicleRepository vehicleRepository,
            MaintenanceDeadlineService deadlineService,
            MaintenanceTicketHistoryService historyService,
            MaintenanceTicketOperatorAccessService operatorAccessService,
            EntityManager entityManager) {
        this.ticketRepository = ticketRepository;
        this.vehicleRepository = vehicleRepository;
        this.deadlineService = deadlineService;
        this.historyService = historyService;
        this.operatorAccessService = operatorAccessService;
        this.entityManager = entityManager;
    }

    public MaintenanceTicketResponse create(CreateMaintenanceTicketRequest request) {
        MaintenanceTicketOperatorAccessService.Operator caller = operatorAccessService.requireOperator();
        Long municipalityId = caller.municipalityId();
        AppUser actor = caller.user();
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
}
