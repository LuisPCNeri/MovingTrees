package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.entities.MaintenanceDeadlineNotification;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;

public interface MaintenanceDeadlineNotificationRepository
        extends JpaRepository<MaintenanceDeadlineNotification, Long> {
    boolean existsByTicket_IdAndRecipient_IdAndType(
            Long ticketId, Long recipientId, MaintenanceDeadlineNotificationType type);

    @Modifying
    @Query(value = """
            insert into maintenance_deadline_notification (
                municipality_id, ticket_id, recipient_id, notification_type, message, remaining_seconds
            ) values (
                :municipalityId, :ticketId, :recipientId, :notificationType, :message, :remainingSeconds
            )
            on conflict (ticket_id, recipient_id, notification_type) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("municipalityId") Long municipalityId,
            @Param("ticketId") Long ticketId,
            @Param("recipientId") Long recipientId,
            @Param("notificationType") String notificationType,
            @Param("message") String message,
            @Param("remainingSeconds") long remainingSeconds);

    @Query("""
            select notification from MaintenanceDeadlineNotification notification
            join fetch notification.ticket
            where notification.recipient.id = :recipientId
              and notification.municipality.id = :municipalityId
            order by notification.createdAt desc, notification.id desc
            """)
    List<MaintenanceDeadlineNotification> findForRecipient(
            @Param("municipalityId") Long municipalityId, @Param("recipientId") Long recipientId);
}
