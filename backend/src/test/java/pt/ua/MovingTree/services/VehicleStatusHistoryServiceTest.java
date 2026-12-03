package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import pt.ua.MovingTree.dtos.VehicleStatusHistoryResponse;
import pt.ua.MovingTree.entities.VehicleStatusEvent;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleStatusEventRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class VehicleStatusHistoryServiceTest {
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleStatusEventRepository statusEventRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private VehicleStatusHistoryService service;

    @Test
    @DisplayName("Returns a paged status history in repository order")
    void returnsPagedStatusHistoryInRepositoryOrder() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.existsByIdAndMunicipality_Id(7L, 10L)).thenReturn(true);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        VehicleStatusEvent first = event(1L, null, VehicleStatus.AVAILABLE, "Vehicle registered",
                "2026-01-01T08:00:00Z");
        VehicleStatusEvent second = event(2L, VehicleStatus.AVAILABLE, VehicleStatus.RESERVED, "Reserved",
                "2026-01-01T09:00:00Z");
        when(statusEventRepository.findByVehicle_IdOrderByOccurredAtAscIdAsc(eq(7L), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(1, 2), 5));

        PagedResponse<VehicleStatusHistoryResponse> response = service.list(7L, 1, 2);

        assertEquals(1, response.page());
        assertEquals(2, response.size());
        assertEquals(5, response.totalElements());
        assertEquals(3, response.totalPages());
        assertEquals(List.of(1L, 2L),
                response.content().stream().map(VehicleStatusHistoryResponse::id).toList());
        assertNull(response.content().getFirst().fromStatus());
        assertEquals(VehicleStatus.RESERVED, response.content().get(1).toStatus());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(2, pageable.getValue().getPageSize());
        verify(callerGuard).requireFleetOperator();
    }

    @Test
    @DisplayName("Returns not found for an unknown or foreign vehicle without querying history")
    void returnsNotFoundForUnknownOrForeignVehicle() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.existsByIdAndMunicipality_Id(99L, 10L)).thenReturn(false);

        VehicleNotFoundException exception = assertThrows(
                VehicleNotFoundException.class, () -> service.list(99L, 0, 20));

        assertEquals("Vehicle not found: 99", exception.getMessage());
        verifyNoInteractions(statusEventRepository);
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101"})
    @DisplayName("Rejects invalid paging before resolving the caller or vehicle")
    void rejectsInvalidPaging(int page, int size) {
        assertThrows(InvalidPagingException.class, () -> service.list(7L, page, size));

        verifyNoInteractions(callerGuard, vehicleRepository, statusEventRepository);
    }

    private VehicleStatusEvent event(
            long id, VehicleStatus fromStatus, VehicleStatus toStatus, String reason, String occurredAt) {
        VehicleStatusEvent event = new VehicleStatusEvent(null, fromStatus, toStatus, reason);
        ReflectionTestUtils.setField(event, "id", id);
        ReflectionTestUtils.setField(event, "occurredAt", Instant.parse(occurredAt));
        return event;
    }
}
