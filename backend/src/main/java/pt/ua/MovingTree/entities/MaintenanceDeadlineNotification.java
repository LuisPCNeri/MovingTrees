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
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "maintenance_deadline_notification")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class MaintenanceDeadlineNotification {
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
    @JoinColumn(name = "recipient_id", nullable = false, updatable = false)
    private AppUser recipient;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 20, updatable = false)
    private MaintenanceDeadlineNotificationType type;

    @Column(name = "message", nullable = false, length = 255, updatable = false)
    private String message;

    @Column(name = "remaining_seconds", nullable = false, updatable = false)
    private Long remainingSeconds;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public MaintenanceDeadlineNotification(
            MaintenanceTicket ticket,
            AppUser recipient,
            MaintenanceDeadlineNotificationType type,
            String message,
            long remainingSeconds) {
        this.municipality = ticket.getMunicipality();
        this.ticket = ticket;
        this.recipient = recipient;
        this.type = type;
        this.message = message;
        this.remainingSeconds = remainingSeconds;
    }
}
