package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.LedgerEntry;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.entities.TeamPaymentAccount;
import pt.ua.MovingTree.entities.Trip;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.LedgerEntryType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.repositories.TeamPaymentAccountRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Ledger payment adapter tests")
class LedgerTestPaymentAdapterTest {
    private static final Instant START = Instant.parse("2030-01-01T10:00:00Z");
    @Mock
    private TeamPaymentAccountRepository accountRepository;
    @Mock
    private LedgerEntryRepository ledgerRepository;

    @Test
    @DisplayName("Charges no overtime at exactly the municipal maximum duration")
    @Requirement("MT-41")
    void chargesNoOvertimeAtMaximumDuration() {
        Fixture fixture = fixture(60);
        Trip trip = trip(fixture, START.plusSeconds(3_600));
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_HOLD)).thenReturn(List.of(hold(fixture)));
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_RELEASE)).thenReturn(List.of());
        when(accountRepository.findByTeam_Id(22L)).thenReturn(Optional.of(fixture.account()));

        new LedgerTestPaymentAdapter(accountRepository, ledgerRepository).process(trip);

        ArgumentCaptor<LedgerEntry> entryCaptor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledgerRepository, times(1)).save(entryCaptor.capture());
        assertEquals(LedgerEntryType.DEPOSIT_RELEASE, entryCaptor.getValue().getType());
        assertEquals(new BigDecimal("-10.00"), entryCaptor.getValue().getAmount());
        assertEquals(new BigDecimal("0.00"), fixture.reservation().getOvertimeCharge());
    }

    @Test
    @DisplayName("Charges overtime for one minute beyond the municipal maximum")
    void chargesOneMinuteAboveMaximum() {
        Fixture fixture = fixture(60);
        Trip trip = trip(fixture, START.plusSeconds(3_660));
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_HOLD)).thenReturn(List.of(hold(fixture)));
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_RELEASE)).thenReturn(List.of());
        when(accountRepository.findByTeam_Id(22L)).thenReturn(Optional.of(fixture.account()));

        new LedgerTestPaymentAdapter(accountRepository, ledgerRepository).process(trip);

        ArgumentCaptor<LedgerEntry> entryCaptor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledgerRepository, times(2)).save(entryCaptor.capture());
        LedgerEntry overtime = entryCaptor.getAllValues().get(1);
        assertEquals(LedgerEntryType.OVERTIME_CHARGE, overtime.getType());
        assertEquals(new BigDecimal("0.50"), overtime.getAmount());
        assertEquals(new BigDecimal("0.50"), fixture.reservation().getOvertimeCharge());
    }

    @Test
    @DisplayName("Releases the deposit when a reservation is cancelled before a trip")
    void releasesDepositForCancelledReservation() {
        Fixture fixture = fixture(60);
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_HOLD)).thenReturn(List.of(hold(fixture)));
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_RELEASE)).thenReturn(List.of());
        when(accountRepository.findByTeam_Id(22L)).thenReturn(Optional.of(fixture.account()));

        new LedgerTestPaymentAdapter(accountRepository, ledgerRepository).releaseDeposit(fixture.reservation());

        ArgumentCaptor<LedgerEntry> entryCaptor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledgerRepository).save(entryCaptor.capture());
        assertEquals(LedgerEntryType.DEPOSIT_RELEASE, entryCaptor.getValue().getType());
        assertEquals(new BigDecimal("-10.00"), entryCaptor.getValue().getAmount());
        assertNull(entryCaptor.getValue().getTrip());
    }

    @Test
    @DisplayName("Does not release a deposit more than once")
    void doesNotReleaseDepositMoreThanOnce() {
        Fixture fixture = fixture(60);
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_HOLD)).thenReturn(List.of(hold(fixture)));
        when(ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                55L, LedgerEntryType.DEPOSIT_RELEASE)).thenReturn(List.of(org.mockito.Mockito.mock(LedgerEntry.class)));

        new LedgerTestPaymentAdapter(accountRepository, ledgerRepository).releaseDeposit(fixture.reservation());

        verify(ledgerRepository, never()).save(any(LedgerEntry.class));
    }

    private Trip trip(Fixture fixture, Instant endedAt) {
        Trip trip = new Trip(fixture.reservation(), START, fixture.hub());
        trip.finish(fixture.hub(), endedAt, BigDecimal.ZERO);
        return trip;
    }

    private LedgerEntry hold(Fixture fixture) {
        return new LedgerEntry(
                fixture.account(), fixture.worker(), fixture.vehicle(), fixture.reservation(), null,
                LedgerEntryType.DEPOSIT_HOLD, new BigDecimal("10.00"),
                Map.of("currency", "EUR", "depositAmount", new BigDecimal("10.00"),
                        "overtimeRatePerMinute", new BigDecimal("0.50"), "maxTripDurationMinutes", 60));
    }

    private Fixture fixture(int maxDurationMinutes) {
        Municipality municipality = new Municipality("test-payment-" + maxDurationMinutes);
        municipality.updateReservationRules(maxDurationMinutes, 25, 15);
        municipality.updatePaymentConfiguration(new BigDecimal("10.00"), new BigDecimal("0.50"));
        Team team = new Team(municipality, "team");
        ReflectionTestUtils.setField(team, "id", 22L);
        AppUser worker = new AppUser(municipality, team, "worker", "worker", "hash", AppUserRole.FIELD_WORKER);
        ReflectionTestUtils.setField(worker, "id", 33L);
        VehicleType type = new VehicleType("cargo", 500, 100, 50, municipality);
        Hub hub = new Hub(municipality, "hub", 0, 0);
        Vehicle vehicle = new Vehicle("MT-PAY-01", type, hub, VehicleStatus.IN_USE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 44L);
        Reservation reservation = new Reservation(
                municipality, vehicle, worker, team, START, START.plusSeconds(7_200),
                maxDurationMinutes, 25, 15);
        ReflectionTestUtils.setField(reservation, "id", 55L);
        TeamPaymentAccount account = new TeamPaymentAccount(municipality, team);
        ReflectionTestUtils.setField(account, "id", 66L);
        return new Fixture(municipality, team, worker, vehicle, hub, reservation, account);
    }

    private record Fixture(
            Municipality municipality, Team team, AppUser worker, Vehicle vehicle,
            Hub hub, Reservation reservation, TeamPaymentAccount account) {
    }
}
