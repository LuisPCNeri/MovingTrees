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
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "maintenance_ticket_telemetry_event", uniqueConstraints = @UniqueConstraint(
        name = "uq_ticket_telemetry_event_identity",
        columnNames = {"telemetry_event_id", "telemetry_event_time"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MaintenanceTicketTelemetryEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    private MaintenanceTicket ticket;

    @Column(name = "telemetry_event_id", nullable = false, updatable = false)
    private Long telemetryEventId;

    @Column(name = "telemetry_event_time", nullable = false, updatable = false)
    private Instant telemetryEventTime;

    @Column(name = "fault_type", nullable = false, length = 50, updatable = false)
    private String faultType;

    @Enumerated(EnumType.STRING)
    @Column(name = "fault_severity", nullable = false, length = 20, updatable = false)
    private MaintenanceTicketSeverity faultSeverity;

    @Column(name = "linked_at", nullable = false, insertable = false, updatable = false)
    private Instant linkedAt;

    public MaintenanceTicketTelemetryEvent(
            MaintenanceTicket ticket,
            Long telemetryEventId,
            Instant telemetryEventTime,
            String faultType,
            MaintenanceTicketSeverity faultSeverity) {
        this.municipality = ticket.getMunicipality();
        this.ticket = ticket;
        this.telemetryEventId = telemetryEventId;
        this.telemetryEventTime = telemetryEventTime;
        this.faultType = faultType;
        this.faultSeverity = faultSeverity;
    }
}
