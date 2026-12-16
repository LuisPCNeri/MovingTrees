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
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "ticket_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MaintenanceTicketEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    private MaintenanceTicket ticket;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20, updatable = false)
    private MaintenanceTicketEventType eventType;

    @ManyToOne
    @JoinColumn(name = "actor_id", updatable = false)
    private AppUser actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 20, updatable = false)
    private MaintenanceTicketStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", length = 20, updatable = false)
    private MaintenanceTicketStatus newStatus;

    @ManyToOne
    @JoinColumn(name = "previous_assignee_id", updatable = false)
    private AppUser previousAssignee;

    @ManyToOne
    @JoinColumn(name = "new_assignee_id", updatable = false)
    private AppUser newAssignee;

    @Column(name = "occurred_at", nullable = false, insertable = false, updatable = false)
    private Instant occurredAt;

    public MaintenanceTicketEvent(
            MaintenanceTicket ticket,
            MaintenanceTicketEventType eventType,
            AppUser actor,
            MaintenanceTicketStatus previousStatus,
            MaintenanceTicketStatus newStatus,
            AppUser previousAssignee,
            AppUser newAssignee) {
        this.municipality = ticket.getMunicipality();
        this.ticket = ticket;
        this.eventType = eventType;
        this.actor = actor;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.previousAssignee = previousAssignee;
        this.newAssignee = newAssignee;
    }
}
