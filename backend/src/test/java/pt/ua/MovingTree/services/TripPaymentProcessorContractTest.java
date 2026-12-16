package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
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
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.LedgerEntryType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.repositories.TeamPaymentAccountRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Trip payment processor contract tests")
class TripPaymentProcessorContractTest {
    @Mock
    private TeamPaymentAccountRepository accountRepository;
    @Mock
    private LedgerEntryRepository ledgerRepository;

    @Test
    @DisplayName("Database test adapter records charge identity and marks it as test")
    void databaseAdapterSatisfiesChargeContract() {
        Fixture fixture = fixture();
        TeamPaymentAccount account = new TeamPaymentAccount(fixture.municipality(), fixture.team());
        when(accountRepository.findByTeam_Id(22L)).thenReturn(Optional.of(account));
        when(ledgerRepository.saveAndFlush(any(LedgerEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        LedgerTestPaymentAdapter adapter = new LedgerTestPaymentAdapter(accountRepository, ledgerRepository);

        assertHoldContract(adapter, fixture.reservation(), () -> {
            ArgumentCaptor<LedgerEntry> captor = ArgumentCaptor.forClass(LedgerEntry.class);
            verify(ledgerRepository).saveAndFlush(captor.capture());
            LedgerEntry entry = captor.getValue();
            return new PaymentObservation(entry.getWorker().getId(), entry.getTeam().getId(),
                    entry.getVehicle().getId(), entry.getAmount(), entry.isTestTransaction());
        });
    }

    @Test
    @DisplayName("In-memory test adapter satisfies the same charge contract")
    void inMemoryAdapterSatisfiesSameChargeContract() {
        Fixture fixture = fixture();
        InMemoryPaymentAdapter adapter = new InMemoryPaymentAdapter();

        assertHoldContract(adapter, fixture.reservation(), () -> adapter.entries.getFirst());
    }

    private void assertHoldContract(
            TripPaymentProcessor adapter, Reservation reservation, Supplier<PaymentObservation> observation) {
        adapter.holdDeposit(reservation);
        PaymentObservation charge = observation.get();
        assertEquals(33L, charge.workerId());
        assertEquals(22L, charge.teamId());
        assertEquals(44L, charge.vehicleId());
        assertEquals(new BigDecimal("10.00"), charge.amount());
        assertTrue(charge.testTransaction());
    }

    private Fixture fixture() {
        Municipality municipality = new Municipality("payments");
        municipality.updatePaymentConfiguration(new BigDecimal("10.00"), new BigDecimal("0.50"));
        Team team = new Team(municipality, "team");
        ReflectionTestUtils.setField(team, "id", 22L);
        AppUser worker = new AppUser(municipality, team, "worker", "worker", "hash", AppUserRole.FIELD_WORKER);
        ReflectionTestUtils.setField(worker, "id", 33L);
        VehicleType vehicleType = new VehicleType("cargo", 500, 100, 50, municipality);
        Hub hub = new Hub(municipality, "hub", 0, 0);
        Vehicle vehicle = new Vehicle("MT-PAY-01", vehicleType, hub, VehicleStatus.RESERVED, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 44L);
        Reservation reservation = new Reservation(
                municipality, vehicle, worker, team,
                Instant.parse("2030-01-01T10:00:00Z"),
                Instant.parse("2030-01-01T11:00:00Z"), 120, 25, 15);
        ReflectionTestUtils.setField(reservation, "id", 55L);
        return new Fixture(municipality, team, reservation);
    }

    private record Fixture(Municipality municipality, Team team, Reservation reservation) {
    }

    private record PaymentObservation(
            Long workerId, Long teamId, Long vehicleId, BigDecimal amount, boolean testTransaction) {
    }

    private static final class InMemoryPaymentAdapter implements TripPaymentProcessor {
        private final List<PaymentObservation> entries = new ArrayList<>();

        @Override
        public void holdDeposit(Reservation reservation) {
            entries.add(new PaymentObservation(
                    reservation.getUser().getId(),
                    reservation.getTeam().getId(),
                    reservation.getVehicle().getId(),
                    reservation.getMunicipality().getDepositAmount(),
                    true));
        }

        @Override
        public void releaseDeposit(Reservation reservation) {
        }

        @Override
        public void process(pt.ua.MovingTree.entities.Trip trip) {
        }
    }
}
