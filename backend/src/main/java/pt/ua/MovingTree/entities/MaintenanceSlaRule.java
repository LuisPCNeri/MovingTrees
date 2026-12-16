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
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "maintenance_sla_rule", uniqueConstraints = @UniqueConstraint(
        name = "uq_maintenance_sla_municipality_severity", columnNames = {"municipality_id", "severity"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MaintenanceSlaRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20, updatable = false)
    private MaintenanceTicketSeverity severity;

    @Column(name = "deadline_hours", nullable = false)
    private Integer deadlineHours;

    public MaintenanceSlaRule(
            Municipality municipality, MaintenanceTicketSeverity severity, int deadlineHours) {
        this.municipality = municipality;
        this.severity = severity;
        this.deadlineHours = deadlineHours;
    }
}
