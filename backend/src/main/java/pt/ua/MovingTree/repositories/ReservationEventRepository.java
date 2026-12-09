package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.ReservationEvent;

public interface ReservationEventRepository extends JpaRepository<ReservationEvent, Long> {
    List<ReservationEvent> findByReservation_IdOrderByOccurredAtAscIdAsc(Long reservationId);

    Page<ReservationEvent> findByReservation_IdOrderByOccurredAtAscIdAsc(
            Long reservationId, Pageable pageable);
}
