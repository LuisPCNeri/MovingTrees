package pt.ua.MovingTree.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Municipality;

public interface MunicipalityRepository extends JpaRepository<Municipality, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select municipality from Municipality municipality where municipality.id = :id")
    Optional<Municipality> findByIdForUpdate(@Param("id") Long id);
}
