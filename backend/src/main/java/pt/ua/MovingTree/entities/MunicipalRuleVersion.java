package pt.ua.MovingTree.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.repositories.MunicipalRuleTeamVehicleTypeRepository.TeamRestriction;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "municipal_rule_version", uniqueConstraints = {
    @UniqueConstraint(name = "uq_municipal_rule_version_number", columnNames = {"municipality_id", "version_number"})
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MunicipalRuleVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @Column(name = "version_number", nullable = false, updatable = false)
    private Integer versionNumber;

    @Column(name = "effective_at", nullable = false, updatable = false)
    private Instant effectiveAt;

    @Column(name = "max_trip_duration_minutes", nullable = false, updatable = false)
    private Integer maxTripDurationMinutes;

    @Column(name = "minimum_battery_percent", nullable = false, updatable = false)
    private Integer minimumBatteryPercent;

    @Column(name = "pickup_window_minutes", nullable = false, updatable = false)
    private Integer pickupWindowMinutes;

    @Column(name = "hub_minimum_occupancy", updatable = false)
    private Integer hubMinimumOccupancy;

    @Column(name = "hub_maximum_occupancy", updatable = false)
    private Integer hubMaximumOccupancy;

    @Column(name = "deposit_amount", nullable = false, updatable = false)
    private BigDecimal depositAmount;

    @Column(name = "overtime_rate_per_minute", nullable = false, updatable = false)
    private BigDecimal overtimeRatePerMinute;

    @Column(name = "availability_target_percent", nullable = false, updatable = false)
    private Integer availabilityTargetPercent;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public MunicipalRuleVersion(
            Municipality municipality, int versionNumber, Instant effectiveAt,
            int maxTripDurationMinutes, int minimumBatteryPercent, int pickupWindowMinutes,
            Integer hubMinimumOccupancy, Integer hubMaximumOccupancy,
            BigDecimal depositAmount, BigDecimal overtimeRatePerMinute, int availabilityTargetPercent) {
        this.municipality = municipality;
        this.versionNumber = versionNumber;
        this.effectiveAt = effectiveAt;
        this.maxTripDurationMinutes = maxTripDurationMinutes;
        this.minimumBatteryPercent = minimumBatteryPercent;
        this.pickupWindowMinutes = pickupWindowMinutes;
        this.hubMinimumOccupancy = hubMinimumOccupancy;
        this.hubMaximumOccupancy = hubMaximumOccupancy;
        this.depositAmount = depositAmount;
        this.overtimeRatePerMinute = overtimeRatePerMinute;
        this.availabilityTargetPercent = availabilityTargetPercent;
    }

    public Map<String, Object> snapshot(List<TeamRestriction> restrictions) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("municipalRuleVersionId", id);
        values.put("version", versionNumber);
        values.put("effectiveAt", effectiveAt.toString());
        values.put("maxTripDurationMinutes", maxTripDurationMinutes);
        values.put("minimumBatteryPercent", minimumBatteryPercent);
        values.put("pickupWindowMinutes", pickupWindowMinutes);
        values.put("hubMinimumOccupancy", hubMinimumOccupancy);
        values.put("hubMaximumOccupancy", hubMaximumOccupancy);
        values.put("depositAmount", depositAmount);
        values.put("overtimeRatePerMinute", overtimeRatePerMinute);
        values.put("availabilityTargetPercent", availabilityTargetPercent);
        values.put("restrictedVehicleTypes", restrictions.stream()
                .map(rule -> Map.of("teamId", rule.teamId(), "vehicleTypeIds", rule.vehicleTypeIds()))
                .toList());
        return Collections.unmodifiableMap(values);
    }
}
