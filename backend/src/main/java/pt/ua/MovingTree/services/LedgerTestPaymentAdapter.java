package pt.ua.MovingTree.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.LedgerEntry;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.TeamPaymentAccount;
import pt.ua.MovingTree.entities.Trip;
import pt.ua.MovingTree.enums.LedgerEntryType;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.repositories.TeamPaymentAccountRepository;

@Component
@Transactional
public class LedgerTestPaymentAdapter implements TripPaymentProcessor {
    private static final String CURRENCY = "EUR";
    private final TeamPaymentAccountRepository accountRepository;
    private final LedgerEntryRepository ledgerRepository;

    public LedgerTestPaymentAdapter(
            TeamPaymentAccountRepository accountRepository,
            LedgerEntryRepository ledgerRepository) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
    }

    @Override
    public void holdDeposit(Reservation reservation) {
        var rules = reservation.getRuleVersion();
        BigDecimal configuredDeposit = rules == null
                ? reservation.getMunicipality().getDepositAmount()
                : rules.getDepositAmount();
        BigDecimal deposit = configuredDeposit.setScale(2, RoundingMode.HALF_UP);
        reservation.recordDepositCharge(deposit);
        if (deposit.signum() == 0) {
            return;
        }
        TeamPaymentAccount account = accountFor(reservation.getTeam(), reservation.getMunicipality());
        ledgerRepository.saveAndFlush(new LedgerEntry(
                account,
                reservation.getUser(),
                reservation.getVehicle(),
                reservation,
                null,
                LedgerEntryType.DEPOSIT_HOLD,
                deposit,
                paymentSnapshot(reservation)));
    }

    @Override
    public void releaseDeposit(Reservation reservation) {
        releaseHeldDeposit(reservation, null);
    }

    @Override
    public void process(Trip trip) {
        var reservation = trip.getReservation();
        releaseHeldDeposit(reservation, trip);
        TeamPaymentAccount account = accountFor(reservation.getTeam(), reservation.getMunicipality());
        var municipality = reservation.getMunicipality();
        var rules = reservation.getRuleVersion();
        BigDecimal overtimeRate = rules == null
                ? municipality.getOvertimeRatePerMinute() : rules.getOvertimeRatePerMinute();
        int maxDuration = rules == null
                ? reservation.getMaxDurationMinutesSnapshot() : rules.getMaxTripDurationMinutes();

        long elapsedMinutes = Duration.between(trip.getStartedAt(), trip.getEndedAt()).toMinutes();
        long overtimeMinutes = Math.max(0, elapsedMinutes - maxDuration);
        BigDecimal overtime = overtimeRate
                .multiply(BigDecimal.valueOf(overtimeMinutes))
                .setScale(2, RoundingMode.HALF_UP);
        reservation.recordOvertimeCharge(overtime);
        if (overtime.signum() > 0) {
            ledgerRepository.save(new LedgerEntry(
                    account, reservation.getUser(), reservation.getVehicle(), reservation, trip,
                    LedgerEntryType.OVERTIME_CHARGE, overtime, paymentSnapshot(reservation)));
        }
    }

    private void releaseHeldDeposit(Reservation reservation, Trip trip) {
        var holds = ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                reservation.getId(), LedgerEntryType.DEPOSIT_HOLD);
        BigDecimal heldDeposit = holds.stream()
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (heldDeposit.signum() <= 0
                || !ledgerRepository.findByReservation_IdAndTypeOrderByIdAsc(
                                reservation.getId(), LedgerEntryType.DEPOSIT_RELEASE)
                        .isEmpty()) {
            return;
        }

        TeamPaymentAccount account = accountFor(reservation.getTeam(), reservation.getMunicipality());
        ledgerRepository.save(new LedgerEntry(
                account,
                reservation.getUser(),
                reservation.getVehicle(),
                reservation,
                trip,
                LedgerEntryType.DEPOSIT_RELEASE,
                heldDeposit.negate(),
                holds.getFirst().getRuleSnapshot()));
    }

    private TeamPaymentAccount accountFor(
            pt.ua.MovingTree.entities.Team team, pt.ua.MovingTree.entities.Municipality municipality) {
        return accountRepository.findByTeam_Id(team.getId())
                .orElseGet(() -> accountRepository.saveAndFlush(new TeamPaymentAccount(municipality, team)));
    }

    private Map<String, Object> paymentSnapshot(Reservation reservation) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        if (reservation.getRuleSnapshot() != null) {
            snapshot.putAll(reservation.getRuleSnapshot());
        } else {
            snapshot.put("depositAmount", reservation.getMunicipality().getDepositAmount());
            snapshot.put("overtimeRatePerMinute", reservation.getMunicipality().getOvertimeRatePerMinute());
            snapshot.put("maxTripDurationMinutes", reservation.getMaxDurationMinutesSnapshot());
        }
        snapshot.put("currency", CURRENCY);
        return snapshot;
    }
}
