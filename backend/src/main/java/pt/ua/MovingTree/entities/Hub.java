package pt.ua.MovingTree.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "hub", uniqueConstraints = @UniqueConstraint(
        name = "uq_hub_municipality_name", columnNames = {"name", "municipality_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class Hub {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    @Column(name = "green_space", nullable = false)
    private boolean greenSpace;

    @Column(name = "min_occupancy")
    private Integer minOccupancy;

    @Column(name = "max_occupancy")
    private Integer maxOccupancy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public Hub(Municipality municipality, String name, double latitude, double longitude) {
        this(municipality, name, latitude, longitude, false);
    }

    public Hub(Municipality municipality, String name, double latitude, double longitude, boolean greenSpace) {
        this.municipality = municipality;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.greenSpace = greenSpace;
    }

    public void update(String name, double latitude, double longitude, boolean greenSpace) {
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.greenSpace = greenSpace;
    }

    public void updateOccupancyLimits(Integer minOccupancy, Integer maxOccupancy) {
        this.minOccupancy = minOccupancy;
        this.maxOccupancy = maxOccupancy;
    }
}
