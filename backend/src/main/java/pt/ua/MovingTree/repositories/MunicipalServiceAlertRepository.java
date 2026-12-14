package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MunicipalServiceAlert;
import pt.ua.MovingTree.enums.MunicipalServiceComponent;

public interface MunicipalServiceAlertRepository extends JpaRepository<MunicipalServiceAlert, Long> {
    Optional<MunicipalServiceAlert> findFirstByMunicipality_IdAndComponentAndRecoveredAtIsNull(
            Long municipalityId, MunicipalServiceComponent component);

    List<MunicipalServiceAlert> findAllByMunicipality_IdAndRecoveredAtIsNullOrderByRaisedAtDescIdDesc(
            Long municipalityId);

    Optional<MunicipalServiceAlert> findByIdAndMunicipality_Id(Long id, Long municipalityId);
}
