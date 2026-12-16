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
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.enums.MunicipalServiceComponent;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "municipal_service_alert")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MunicipalServiceAlert {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @Enumerated(EnumType.STRING)
    @Column(name = "component", nullable = false, length = 20, updatable = false)
    private MunicipalServiceComponent component;

    @Column(name = "threshold_value", nullable = false, updatable = false)
    private BigDecimal thresholdValue;

    @Column(name = "observed_value", nullable = false)
    private BigDecimal observedValue;

    @Column(name = "raised_at", nullable = false, insertable = false, updatable = false)
    private Instant raisedAt;

    @Column(name = "last_checked_at", nullable = false)
    private Instant lastCheckedAt;

    @Column(name = "recovered_at")
    private Instant recoveredAt;

    public MunicipalServiceAlert(
            Municipality municipality,
            MunicipalServiceComponent component,
            BigDecimal thresholdValue,
            BigDecimal observedValue,
            Instant checkedAt) {
        this.municipality = municipality;
        this.component = component;
        this.thresholdValue = thresholdValue;
        this.observedValue = observedValue;
        this.lastCheckedAt = checkedAt;
    }

    public void observe(BigDecimal observedValue, Instant checkedAt) {
        this.observedValue = observedValue;
        this.lastCheckedAt = checkedAt;
    }

    public void recover(Instant at) {
        this.lastCheckedAt = at;
        this.recoveredAt = at;
    }
}
