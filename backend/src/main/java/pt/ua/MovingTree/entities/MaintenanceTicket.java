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
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "maintenance_ticket")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MaintenanceTicket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @Column(name = "type", nullable = false, length = 50, updatable = false)
    private String type;

    @Column(name = "description", length = 2000, updatable = false)
    private String description;

    @ManyToOne
    @JoinColumn(name = "reporter_id", updatable = false)
    private AppUser reporter;

    @Column(name = "photo_key", length = 36, updatable = false)
    private String photoKey;

    @Column(name = "photo_content_type", length = 40, updatable = false)
    private String photoContentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private MaintenanceTicketSeverity severity;

    @Column(name = "deadline", nullable = false)
    private Instant deadline;

    @ManyToOne
    @JoinColumn(name = "assignee_id")
    private AppUser assignee;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private MaintenanceTicketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private MaintenanceTicketSource source;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    public MaintenanceTicket(
            Vehicle vehicle,
            String type,
            MaintenanceTicketSeverity severity,
            Instant deadline,
            MaintenanceTicketSource source) {
        this(vehicle, type, severity, deadline, source, null, null, null, null);
    }

    public MaintenanceTicket(
            Vehicle vehicle,
            String type,
            MaintenanceTicketSeverity severity,
            Instant deadline,
            MaintenanceTicketSource source,
            String description,
            AppUser reporter,
            String photoKey,
            String photoContentType) {
        this.municipality = vehicle.getMunicipality();
        this.vehicle = vehicle;
        this.type = type;
        this.severity = severity;
        this.deadline = deadline;
        this.source = source;
        this.description = description;
        this.reporter = reporter;
        this.photoKey = photoKey;
        this.photoContentType = photoContentType;
        this.status = MaintenanceTicketStatus.OPEN;
    }

    public void assign(AppUser technician) {
        this.assignee = technician;
    }

    public boolean escalateSeverity(MaintenanceTicketSeverity severity, Instant suggestedDeadline) {
        if (severityRank(severity) <= severityRank(this.severity)) {
            return false;
        }
        this.severity = severity;
        if (suggestedDeadline.isBefore(deadline)) {
            this.deadline = suggestedDeadline;
        }
        return true;
    }

    public void advanceTo(MaintenanceTicketStatus status, Instant at) {
        this.status = status;
        if (status == MaintenanceTicketStatus.IN_PROGRESS) {
            this.startedAt = at;
        } else if (status == MaintenanceTicketStatus.RESOLVED) {
            this.resolvedAt = at;
        } else if (status == MaintenanceTicketStatus.CLOSED) {
            this.closedAt = at;
        }
    }

    private int severityRank(MaintenanceTicketSeverity value) {
        return switch (value) {
            case LOW -> 0;
            case MEDIUM -> 1;
            case HIGH -> 2;
            case CRITICAL -> 3;
        };
    }
}
