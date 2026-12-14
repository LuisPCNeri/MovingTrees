package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.dtos.MaintenanceTicketDetailsResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketTelemetryEventRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketEventRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketSpecifications;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class MaintenanceTicketQueryService {
    public static final int MAX_PAGE_SIZE = 100;

    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceTicketEventRepository eventRepository;
    private final MaintenanceTicketTelemetryEventRepository telemetryEventRepository;
    private final MaintenanceTicketInterventionRepository interventionRepository;
    private final CallerGuard callerGuard;
    private final Clock clock;

    public MaintenanceTicketQueryService(
            MaintenanceTicketRepository ticketRepository,
            MaintenanceTicketEventRepository eventRepository,
            MaintenanceTicketTelemetryEventRepository telemetryEventRepository,
            MaintenanceTicketInterventionRepository interventionRepository,
            CallerGuard callerGuard,
            Clock clock) {
        this.ticketRepository = ticketRepository;
        this.eventRepository = eventRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.interventionRepository = interventionRepository;
        this.callerGuard = callerGuard;
        this.clock = clock;
    }

    public PagedResponse<MaintenanceTicketResponse> list(
            int page,
            int size,
            MaintenanceTicketStatus status,
            MaintenanceTicketSeverity severity,
            Long vehicleId,
            Long assigneeId,
            Boolean overdue) {
        if (page < 0) {
            throw new InvalidPagingException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPagingException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        Long municipalityId = callerGuard.requireFleetOperator();
        Instant now = clock.instant();
        Page<pt.ua.MovingTree.entities.MaintenanceTicket> tickets = ticketRepository.findAll(
                MaintenanceTicketSpecifications.forMunicipality(
                        municipalityId, status, severity, vehicleId, assigneeId, overdue, now),
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("deadline"), Sort.Order.asc("id"))));
        return PagedResponse.from(tickets.map(MaintenanceTicketResponse::from));
    }

    public MaintenanceTicketDetailsResponse getById(Long ticketId) {
        Long municipalityId = callerGuard.requireFleetOperator();
        MaintenanceTicket ticket = ticketRepository.findByIdAndMunicipality_Id(ticketId, municipalityId)
                .orElseThrow(() -> new MaintenanceTicketNotFoundException(ticketId));
        return MaintenanceTicketDetailsResponse.from(
                ticket,
                eventRepository.findByTicket_IdOrderByOccurredAtAscIdAsc(ticketId),
                telemetryEventRepository.findByTicket_IdOrderByTelemetryEventTimeAscIdAsc(ticketId),
                interventionRepository.findByTicket_IdOrderByPerformedAtAscIdAsc(ticketId));
    }
}
