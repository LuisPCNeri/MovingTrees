package pt.ua.MovingTree.services;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.MaintenanceTicketTelemetryEvent;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketTelemetryEventRepository;

@Service
@Transactional
public class AutomaticMaintenanceTicketService {
    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketTelemetryEventRepository telemetryLinkRepository;
    private final MaintenanceDeadlineService deadlineService;
    private final MaintenanceTicketHistoryService historyService;
    private final TelemetryFaultTicketMapper faultTicketMapper;
    private final AutomaticTicketCreatedNotifier notifier;

    public AutomaticMaintenanceTicketService(
            MaintenanceTicketRepository ticketRepository,
            MaintenanceTicketTelemetryEventRepository telemetryLinkRepository,
            MaintenanceDeadlineService deadlineService,
            MaintenanceTicketHistoryService historyService,
            TelemetryFaultTicketMapper faultTicketMapper,
            AutomaticTicketCreatedNotifier notifier) {
        this.ticketRepository = ticketRepository;
        this.telemetryLinkRepository = telemetryLinkRepository;
        this.deadlineService = deadlineService;
        this.historyService = historyService;
        this.faultTicketMapper = faultTicketMapper;
        this.notifier = notifier;
    }

    public Optional<MaintenanceTicket> createFromFault(Vehicle vehicle, TelemetryEventEntity event) {
        if (event.getType() != TelemetryEventType.FAULT) {
            return Optional.empty();
        }
        Optional<TelemetryFaultTicketMapper.Mapping> mapping = faultTicketMapper.map(event.getPayload());
        if (mapping.isEmpty()) {
            return Optional.empty();
        }
        Optional<MaintenanceTicketTelemetryEvent> existingLink =
                telemetryLinkRepository.findByTelemetryEventIdAndTelemetryEventTime(
                        event.getId(), event.getEventTime());
        if (existingLink.isPresent()) {
            return Optional.of(existingLink.get().getTicket());
        }

        TelemetryFaultTicketMapper.Mapping fault = mapping.get();
        String faultType = (String) event.getPayload().get("fault_type");
        MaintenanceTicket ticket = ticketRepository
                .findFirstByVehicle_IdAndTypeAndStatusNotOrderByIdAsc(
                        vehicle.getId(), fault.type().code(), MaintenanceTicketStatus.CLOSED)
                .orElse(null);
        boolean created = ticket == null;
        if (created) {
            ticket = new MaintenanceTicket(
                    vehicle,
                    fault.type().code(),
                    fault.severity(),
                    deadlineService.deadlineFor(vehicle.getMunicipality().getId(), fault.severity()),
                    MaintenanceTicketSource.TELEMETRY);
            ticket = ticketRepository.saveAndFlush(ticket);
            historyService.record(
                    ticket,
                    MaintenanceTicketEventType.CREATED,
                    null,
                    null,
                    MaintenanceTicketStatus.OPEN,
                    null,
                    null);
            notifier.notifyOperators(ticket);
        } else if (ticket.escalateSeverity(
                fault.severity(),
                deadlineService.deadlineFor(vehicle.getMunicipality().getId(), fault.severity()))) {
            ticket = ticketRepository.saveAndFlush(ticket);
        }
        telemetryLinkRepository.saveAndFlush(new MaintenanceTicketTelemetryEvent(
                ticket, event.getId(), event.getEventTime(), faultType, fault.severity()));
        return Optional.of(ticket);
    }
}
