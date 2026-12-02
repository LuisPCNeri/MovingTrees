package pt.ua.MovingTree.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Municipality;

public interface MunicipalityRepository extends JpaRepository<Municipality, Long> {
}
