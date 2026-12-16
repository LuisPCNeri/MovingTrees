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
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "trip")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class Trip {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false)
    private Reservation reservation;

    @ManyToOne(optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @ManyToOne(optional = false)
    @JoinColumn(name = "origin_hub_id", nullable = false, updatable = false)
    private Hub originHub;

    @ManyToOne
    @JoinColumn(name = "end_hub_id")
    private Hub endHub;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "distance_km", nullable = false)
    private BigDecimal distanceKm = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TripStatus status;

    public Trip(
            Reservation reservation,
            Instant startedAt,
            Hub originHub) {
        this.municipality = reservation.getMunicipality();
        this.reservation = reservation;
        this.vehicle = reservation.getVehicle();
        this.user = reservation.getUser();
        this.originHub = originHub;
        this.startedAt = startedAt;
        this.status = TripStatus.ACTIVE;
    }

    public void finish(Hub hub, Instant endedAt, BigDecimal distanceKm) {
        this.endHub = hub;
        this.endedAt = endedAt;
        this.distanceKm = distanceKm;
        this.status = TripStatus.PAST;
    }
}
