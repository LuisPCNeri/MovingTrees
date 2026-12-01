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

@Entity
@Table(name = "hub", uniqueConstraints = {
        @UniqueConstraint(name = "uq_hub_municipality_code", columnNames = {"municipality_id", "code"}),
        @UniqueConstraint(name = "uq_hub_id_municipality", columnNames = {"id", "municipality_id"})
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Hub {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @Column(name = "code", nullable = false)
    private String code;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public Hub(Municipality municipality, String code, double latitude, double longitude) {
        this.municipality = municipality;
        this.code = code;
        this.latitude = latitude;
        this.longitude = longitude;
    }
}
