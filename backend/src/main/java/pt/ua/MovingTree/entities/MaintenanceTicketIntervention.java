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
import pt.ua.MovingTree.enums.MaintenanceInterventionType;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "maintenance_ticket_intervention")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MaintenanceTicketIntervention {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    private MaintenanceTicket ticket;

    @ManyToOne(optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @Enumerated(EnumType.STRING)
    @Column(name = "intervention_type", nullable = false, length = 30, updatable = false)
    private MaintenanceInterventionType type;

    @Column(name = "notes", length = 2000, updatable = false)
    private String notes;

    @ManyToOne(optional = false)
    @JoinColumn(name = "performed_by_id", nullable = false, updatable = false)
    private AppUser performedBy;

    @Column(name = "performed_at", nullable = false, updatable = false)
    private Instant performedAt;

    public MaintenanceTicketIntervention(
            MaintenanceTicket ticket,
            MaintenanceInterventionType type,
            String notes,
            AppUser performedBy,
            Instant performedAt) {
        this.municipality = ticket.getMunicipality();
        this.ticket = ticket;
        this.vehicle = ticket.getVehicle();
        this.type = type;
        this.notes = notes;
        this.performedBy = performedBy;
        this.performedAt = performedAt;
    }
}
