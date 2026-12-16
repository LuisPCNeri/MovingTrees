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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "vehicle_type", uniqueConstraints = @UniqueConstraint(
        name = "uq_vehicle_type_name", columnNames = "name"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class VehicleType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(name = "name", nullable = false)
    private String name;

    @Positive
    @Column(name = "battery_capacity", nullable = false)
    private Integer batteryCapacity;

    @Positive
    @Column(name = "max_load", nullable = false)
    private Integer maxLoad;

    @Positive
    @Column(name = "autonomy", nullable = false)
    private Integer autonomy;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    public VehicleType(String name, Integer batteryCapacity, Integer maxLoad, Integer autonomy, Municipality municipality) {
        this.name = name;
        this.batteryCapacity = batteryCapacity;
        this.maxLoad = maxLoad;
        this.autonomy = autonomy;
        this.municipality = municipality;
    }

    public void updateCharacteristics(String name, Integer batteryCapacity, Integer maxLoad, Integer autonomy) {
        this.name = name;
        this.batteryCapacity = batteryCapacity;
        this.maxLoad = maxLoad;
        this.autonomy = autonomy;
    }
}
