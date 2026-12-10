package pt.ua.MovingTree.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import pt.ua.MovingTree.enums.ReservationStatus;

@Entity
@Table(name = "reservation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @ManyToOne(optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @Column(name = "start_at", nullable = false, updatable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false, updatable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "max_duration_minutes_snapshot", nullable = false, updatable = false)
    private Integer maxDurationMinutesSnapshot;

    @Column(name = "min_battery_percent_snapshot", nullable = false, updatable = false)
    private Integer minBatteryPercentSnapshot;

    @Column(name = "pickup_window_minutes_snapshot", nullable = false, updatable = false)
    private Integer pickupWindowMinutesSnapshot;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deposit_charge", nullable = false)
    private BigDecimal depositCharge;

    @Column(name = "overtime_charge", nullable = false)
    private BigDecimal overtimeCharge;

    public Reservation(
            Municipality municipality,
            Vehicle vehicle,
            AppUser user,
            Team team,
            Instant startAt,
            Instant endAt,
            int maxDurationMinutesSnapshot,
            int minBatteryPercentSnapshot,
            int pickupWindowMinutesSnapshot) {
        this.municipality = municipality;
        this.vehicle = vehicle;
        this.user = user;
        this.team = team;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = ReservationStatus.CONFIRMED;
        this.maxDurationMinutesSnapshot = maxDurationMinutesSnapshot;
        this.minBatteryPercentSnapshot = minBatteryPercentSnapshot;
        this.pickupWindowMinutesSnapshot = pickupWindowMinutesSnapshot;
        this.depositCharge = BigDecimal.ZERO;
        this.overtimeCharge = BigDecimal.ZERO;
    }

    public void complete() {
        this.status = ReservationStatus.COMPLETED;
    }

    public void startTrip() {
        this.status = ReservationStatus.IN_PROGRESS;
    }

    public void recordDepositCharge(BigDecimal amount) {
        this.depositCharge = amount;
    }

    public void recordOvertimeCharge(BigDecimal amount) {
        this.overtimeCharge = amount;
    }

    public void cancel() {
        this.status = ReservationStatus.CANCELLED;
    }

    public void expire() {
        this.status = ReservationStatus.EXPIRED;
    }
}
