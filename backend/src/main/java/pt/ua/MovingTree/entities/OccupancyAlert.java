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
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "occupancy_alert")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.HUB_CONDITION)
public class OccupancyAlert {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "hub_id", nullable = false, updatable = false)
    private Hub hub;

    @Enumerated(EnumType.STRING)
    @Column(name = "limit_type", nullable = false, length = 20)
    private OccupancyLimitType limitType;

    @Column(name = "raised_at", nullable = false, updatable = false)
    private Instant raisedAt;

    @Column(name = "cleared_at")
    private Instant clearedAt;

    public OccupancyAlert(Hub hub, OccupancyLimitType limitType) {
        this(hub, limitType, Instant.now());
    }

    public OccupancyAlert(Hub hub, OccupancyLimitType limitType, Instant raisedAt) {
        this.hub = hub;
        this.limitType = limitType;
        this.raisedAt = raisedAt;
    }

    public void clear(Instant clearedAt) {
        this.clearedAt = clearedAt;
    }
}
