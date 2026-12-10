package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketEventRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketTelemetryEventRepository;
import pt.ua.MovingTree.security.CallerGuard;

@DisplayName("Maintenance ticket queries")
class MaintenanceTicketQueryServiceTest {
    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final MaintenanceTicketEventRepository eventRepository = mock(MaintenanceTicketEventRepository.class);
    private final MaintenanceTicketTelemetryEventRepository telemetryEventRepository =
            mock(MaintenanceTicketTelemetryEventRepository.class);
    private final MaintenanceTicketInterventionRepository interventionRepository =
            mock(MaintenanceTicketInterventionRepository.class);
    private final CallerGuard callerGuard = mock(CallerGuard.class);
    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneOffset.UTC);
    private final MaintenanceTicketQueryService service =
            new MaintenanceTicketQueryService(
                    ticketRepository,
                    eventRepository,
                    telemetryEventRepository,
                    interventionRepository,
                    callerGuard,
                    clock);

    @Test
    @DisplayName("Rejects invalid ticket list paging")
    void rejectsInvalidPaging() {
        assertThrows(InvalidPagingException.class, () -> service.list(0, 0, null, null, null, null, null));
        verifyNoInteractions(ticketRepository, callerGuard);
    }

    @Test
    @DisplayName("Returns the requested page of municipality ticket results")
    void returnsPagedTicketResults() {
        when(callerGuard.requireFleetOperator()).thenReturn(17L);
        when(ticketRepository.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        var result = service.list(0, 10, null, null, null, null, null);

        assertEquals(0, result.totalElements());
        verify(ticketRepository).findAll(any(Specification.class), any(PageRequest.class));
    }
}
