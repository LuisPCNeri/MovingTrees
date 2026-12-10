package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;

public interface MunicipalRuleVersionRepository extends JpaRepository<MunicipalRuleVersion, Long> {
    @Query("""
            select version from MunicipalRuleVersion version
            where version.municipality.id = :municipalityId
              and version.effectiveAt <= :at
            order by version.effectiveAt desc, version.versionNumber desc
            """)
    List<MunicipalRuleVersion> findEffective(
            @Param("municipalityId") Long municipalityId, @Param("at") Instant at,
            org.springframework.data.domain.Pageable pageable);

    default Optional<MunicipalRuleVersion> findEffectiveAt(Long municipalityId, Instant at) {
        return findEffective(municipalityId, at, org.springframework.data.domain.PageRequest.of(0, 1))
                .stream().findFirst();
    }

    List<MunicipalRuleVersion> findAllByMunicipality_IdOrderByVersionNumberDesc(Long municipalityId);

    @Query("select coalesce(max(version.versionNumber), 0) from MunicipalRuleVersion version "
            + "where version.municipality.id = :municipalityId")
    int lastVersionNumber(@Param("municipalityId") Long municipalityId);
}
