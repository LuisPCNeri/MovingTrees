package pt.ua.MovingTree.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "municipality")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Municipality {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, unique = true)
    private String name;

    @Column(name = "max_reservation_duration_minutes", nullable = false)
    private Integer maxReservationDurationMinutes;

    @Column(name = "min_reservation_battery_percent", nullable = false)
    private Integer minReservationBatteryPercent;

    @Column(name = "reservation_pickup_window_minutes", nullable = false)
    private Integer reservationPickupWindowMinutes;

    @Column(name = "deposit_amount", nullable = false)
    private BigDecimal depositAmount = BigDecimal.ZERO;

    @Column(name = "overtime_rate_per_minute", nullable = false)
    private BigDecimal overtimeRatePerMinute = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public Municipality(String name) {
        this.name = name;
        this.maxReservationDurationMinutes = 120;
        this.minReservationBatteryPercent = 25;
        this.reservationPickupWindowMinutes = 15;
    }

    public void updateReservationRules(
            int maxDurationMinutes, int minBatteryPercent, int pickupWindowMinutes) {
        this.maxReservationDurationMinutes = maxDurationMinutes;
        this.minReservationBatteryPercent = minBatteryPercent;
        this.reservationPickupWindowMinutes = pickupWindowMinutes;
    }

    public void updatePaymentConfiguration(BigDecimal depositAmount, BigDecimal overtimeRatePerMinute) {
        this.depositAmount = depositAmount;
        this.overtimeRatePerMinute = overtimeRatePerMinute;
    }

    public void updateMunicipalRuleValues(
            int maxDurationMinutes,
            int minBatteryPercent,
            int pickupWindowMinutes,
            BigDecimal depositAmount,
            BigDecimal overtimeRatePerMinute) {
        this.maxReservationDurationMinutes = maxDurationMinutes;
        this.minReservationBatteryPercent = minBatteryPercent;
        this.reservationPickupWindowMinutes = pickupWindowMinutes;
        this.depositAmount = depositAmount;
        this.overtimeRatePerMinute = overtimeRatePerMinute;
    }
}
