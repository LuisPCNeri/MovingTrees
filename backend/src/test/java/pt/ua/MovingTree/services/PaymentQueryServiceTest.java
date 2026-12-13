package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import pt.ua.MovingTree.entities.LedgerEntry;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.InvalidTripFilterException;
import pt.ua.MovingTree.exceptions.PaymentMovementNotFoundException;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class PaymentQueryServiceTest {
    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-02-01T00:00:00Z");

    @Mock
    private LedgerEntryRepository ledgerRepository;
    @Mock
    private CallerGuard callerGuard;

    private PaymentQueryService service;

    @BeforeEach
    void setUp() {
        service = new PaymentQueryService(ledgerRepository, callerGuard);
    }

    @Test
    void appliesTeamPeriodMunicipalityAndPagingFilters() {
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(11L);
        when(ledgerRepository.findForMunicipality(
                org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(FROM), org.mockito.ArgumentMatchers.eq(TO),
                org.mockito.ArgumentMatchers.any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 5), 0));

        var result = service.list(7L, FROM, TO, 1, 5);

        assertEquals(1, result.page());
        assertEquals(5, result.size());
        assertEquals(0, result.totalElements());
        verify(ledgerRepository).findForMunicipality(
                org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(FROM), org.mockito.ArgumentMatchers.eq(TO),
                org.mockito.ArgumentMatchers.argThat(pageable -> pageable.getSort().isSorted()
                        && pageable.getSort().getOrderFor("createdAt").isDescending()
                        && pageable.getSort().getOrderFor("id").isDescending()));
    }

    @Test
    void defaultsMissingTeamAndPeriodFilters() {
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(11L);
        when(ledgerRepository.findForMunicipality(
                org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(Instant.EPOCH),
                org.mockito.ArgumentMatchers.eq(Instant.parse("9999-12-31T23:59:59Z")),
                org.mockito.ArgumentMatchers.any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.<LedgerEntry>of()));

        service.list(null, null, null, 0, 20);

        verify(ledgerRepository).findForMunicipality(
                org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(Instant.EPOCH),
                org.mockito.ArgumentMatchers.eq(Instant.parse("9999-12-31T23:59:59Z")),
                org.mockito.ArgumentMatchers.any(PageRequest.class));
    }

    @Test
    void rejectsInvalidPeriodsAndTeamIds() {
        assertThrows(InvalidReservationPeriodException.class, () -> service.list(null, FROM, FROM, 0, 20));
        assertThrows(InvalidReservationPeriodException.class, () -> service.list(null, TO, FROM, 0, 20));
        assertThrows(InvalidTripFilterException.class, () -> service.list(0L, FROM, TO, 0, 20));
        verify(callerGuard, never()).requireMunicipalAdministrator();
        verify(ledgerRepository, never()).findForMunicipality(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsInvalidPaging() {
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, -1, 20));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 0));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 101));
        verify(callerGuard, never()).requireMunicipalAdministrator();
    }

    @Test
    void requiresMunicipalAdministrator() {
        when(callerGuard.requireMunicipalAdministrator()).thenThrow(new ForbiddenOperationException("Forbidden"));

        assertThrows(ForbiddenOperationException.class, () -> service.list(null, null, null, 0, 20));
        verify(ledgerRepository, never()).findForMunicipality(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void detailLookupIsScopedToCallerMunicipality() {
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(11L);
        when(ledgerRepository.findByIdAndMunicipality_Id(42L, 11L)).thenReturn(java.util.Optional.empty());

        assertThrows(PaymentMovementNotFoundException.class, () -> service.get(42L));

        verify(ledgerRepository).findByIdAndMunicipality_Id(42L, 11L);
    }
}
