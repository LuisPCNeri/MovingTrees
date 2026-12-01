package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;
import pt.ua.MovingTree.entities.Vehicle;

public interface VehicleRepository extends Repository<Vehicle, String> {
    @EntityGraph(attributePaths = {"municipality", "hub"})
    List<Vehicle> findAllByOrderBySerialAsc();
}
