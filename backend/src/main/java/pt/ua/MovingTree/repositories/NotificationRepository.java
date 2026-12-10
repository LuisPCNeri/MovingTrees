package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByRecipient_IdOrderByCreatedAtDescIdDesc(Long recipientId);

    List<Notification> findByRecipient_IdAndReadFalseOrderByCreatedAtDescIdDesc(Long recipientId);

    long countByRecipient_IdAndReadFalse(Long recipientId);
}
