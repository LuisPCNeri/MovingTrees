package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.mockito.ArgumentCaptor;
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
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.repositories.TeamPaymentAccountRepository;
import pt.ua.MovingTree.services.LedgerTestPaymentAdapter;
import pt.ua.MovingTree.services.TripPaymentProcessor;

public class PaymentAdapterContractSteps {
    private static final BigDecimal EXPECTED_DEPOSIT = new BigDecimal("10.00");

    private Fixture fixture;
    private TeamPaymentAccountRepository accountRepository;
    private LedgerEntryRepository ledgerRepository;
    private InMemoryPaymentAdapter alternateAdapter;

    @Given("the replaceable payment adapter contract fixture is prepared")
    public void prepareReplaceablePaymentAdapterFixture() {
        Municipality municipality = new Municipality("payments");
        municipality.updatePaymentConfiguration(EXPECTED_DEPOSIT, new BigDecimal("0.50"));
        Team team = new Team(municipality, "team");
        ReflectionTestUtils.setField(team, "id", 22L);
        AppUser worker = new AppUser(
                municipality, team, "worker", "worker", "hash", AppUserRole.FIELD_WORKER);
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
        fixture = new Fixture(municipality, team, reservation);

        accountRepository = mock(TeamPaymentAccountRepository.class);
        ledgerRepository = mock(LedgerEntryRepository.class);
        TeamPaymentAccount account = new TeamPaymentAccount(municipality, team);
        when(accountRepository.findByTeam_Id(22L)).thenReturn(Optional.of(account));
        when(ledgerRepository.saveAndFlush(any(LedgerEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        alternateAdapter = new InMemoryPaymentAdapter();
    }

    @When("the ledger adapter and an in-memory processor hold its deposit")
    public void holdDepositWithBothPaymentProcessors() {
        new LedgerTestPaymentAdapter(accountRepository, ledgerRepository).holdDeposit(fixture.reservation());
        alternateAdapter.holdDeposit(fixture.reservation());
    }

    @Then("both processors record the same test-only deposit without moving money")
    public void verifyEquivalentTestOnlyPaymentHolds() {
        ArgumentCaptor<LedgerEntry> captor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(accountRepository).findByTeam_Id(22L);
        verify(ledgerRepository).saveAndFlush(captor.capture());
        verifyNoMoreInteractions(accountRepository, ledgerRepository);

        LedgerEntry ledgerHold = captor.getValue();
        PaymentObservation productionObservation = new PaymentObservation(
                ledgerHold.getReservation().getId(),
                ledgerHold.getWorker().getId(),
                ledgerHold.getTeam().getId(),
                ledgerHold.getVehicle().getId(),
                ledgerHold.getAmount(),
                ledgerHold.isTestTransaction());
        PaymentObservation alternateObservation = alternateAdapter.entries().getFirst();

        assertEquals(new PaymentObservation(55L, 33L, 22L, 44L, EXPECTED_DEPOSIT, true),
                productionObservation);
        assertEquals(productionObservation, alternateObservation);
        assertEquals(EXPECTED_DEPOSIT, fixture.reservation().getDepositCharge());
        assertTrue(ledgerHold.isTestTransaction(), "the ledger hold must be explicitly marked test-only");
        assertEquals(0, alternateAdapter.moneyMovementCount(),
                "the alternate test implementation must not move money");
    }

    private record Fixture(Municipality municipality, Team team, Reservation reservation) {
    }

    private record PaymentObservation(
            Long reservationId,
            Long workerId,
            Long teamId,
            Long vehicleId,
            BigDecimal amount,
            boolean testTransaction) {
    }

    private static final class InMemoryPaymentAdapter implements TripPaymentProcessor {
        private final List<PaymentObservation> entries = new ArrayList<>();

        @Override
        public void holdDeposit(Reservation reservation) {
            entries.add(new PaymentObservation(
                    reservation.getId(),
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

        private List<PaymentObservation> entries() {
            return entries;
        }

        private int moneyMovementCount() {
            return 0;
        }
    }
}
