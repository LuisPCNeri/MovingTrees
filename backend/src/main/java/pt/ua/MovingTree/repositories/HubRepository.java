package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;
import pt.ua.MovingTree.entities.Hub;

public interface HubRepository extends Repository<Hub, Long> {
    @EntityGraph(attributePaths = "municipality")
    List<Hub> findAllByOrderByMunicipality_NameAscCodeAsc();
}
