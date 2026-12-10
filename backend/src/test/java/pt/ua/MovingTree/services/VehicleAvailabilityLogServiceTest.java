package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityLogResponse;
import pt.ua.MovingTree.entities.AvailabilityEvent;
import pt.ua.MovingTree.enums.AvailabilityStatus;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AvailabilityEventRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class VehicleAvailabilityLogServiceTest {
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private AvailabilityEventRepository availabilityEventRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private VehicleAvailabilityLogService service;

    @Test
    @DisplayName("Returns availability entries in repository chronological order")
    @Requirement("MT-45")
    void returnsAvailabilityEntriesInChronologicalOrder() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.existsByIdAndMunicipality_Id(7L, 10L)).thenReturn(true);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        AvailabilityEvent blocked = event(1L, AvailabilityStatus.AVAILABLE,
                AvailabilityStatus.UNAVAILABLE, "Vehicle unavailable: insufficient battery",
                "2026-01-01T08:00:00Z");
        AvailabilityEvent recovered = event(2L, AvailabilityStatus.UNAVAILABLE,
                AvailabilityStatus.AVAILABLE, "recovered", "2026-01-01T09:00:00Z");
        when(availabilityEventRepository.findByVehicle_IdOrderByOccurredAtAscIdAsc(
                eq(7L), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(blocked, recovered), PageRequest.of(1, 2), 5));

        PagedResponse<VehicleAvailabilityLogResponse> response = service.list(7L, 1, 2);

        assertEquals(1, response.page());
        assertEquals(2, response.size());
        assertEquals(5, response.totalElements());
        assertEquals(3, response.totalPages());
        assertEquals(List.of(1L, 2L),
                response.content().stream().map(VehicleAvailabilityLogResponse::id).toList());
        assertEquals(AvailabilityStatus.UNAVAILABLE, response.content().getFirst().toStatus());
        assertEquals(AvailabilityStatus.AVAILABLE, response.content().get(1).toStatus());
        assertEquals("recovered", response.content().get(1).reason());
        assertEquals(Instant.parse("2026-01-01T09:00:00Z"),
                response.content().get(1).occurredAt());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(2, pageable.getValue().getPageSize());
        verify(callerGuard).requireFleetOperator();
    }

    @Test
    @DisplayName("Returns not found for an unknown or foreign vehicle without querying the log")
    void returnsNotFoundForUnknownOrForeignVehicle() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.existsByIdAndMunicipality_Id(99L, 10L)).thenReturn(false);

        VehicleNotFoundException exception = assertThrows(
                VehicleNotFoundException.class, () -> service.list(99L, 0, 20));

        assertEquals("Vehicle not found: 99", exception.getMessage());
        verifyNoInteractions(availabilityEventRepository);
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101"})
    @DisplayName("Rejects invalid paging before resolving the caller or vehicle")
    void rejectsInvalidPaging(int page, int size) {
        assertThrows(InvalidPagingException.class, () -> service.list(7L, page, size));

        verifyNoInteractions(callerGuard, vehicleRepository, availabilityEventRepository);
    }

    private AvailabilityEvent event(
            long id,
            AvailabilityStatus fromStatus,
            AvailabilityStatus toStatus,
            String reason,
            String occurredAt) {
        AvailabilityEvent event = new AvailabilityEvent(null, fromStatus, toStatus, reason);
        ReflectionTestUtils.setField(event, "id", id);
        ReflectionTestUtils.setField(event, "occurredAt", Instant.parse(occurredAt));
        return event;
    }
}
