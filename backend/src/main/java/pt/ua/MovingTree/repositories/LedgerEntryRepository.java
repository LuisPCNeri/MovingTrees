package pt.ua.MovingTree.repositories;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.entities.LedgerEntry;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {
    @EntityGraph(attributePaths = {"team", "worker", "vehicle"})
    Optional<LedgerEntry> findByIdAndMunicipality_Id(Long id, Long municipalityId);

    @Query("""
            select coalesce(sum(entry.amount), 0) from LedgerEntry entry
            where entry.teamAccount.id = :accountId
              and entry.municipality.id = :municipalityId
            """)
    BigDecimal balanceForAccount(
            @Param("municipalityId") Long municipalityId, @Param("accountId") Long accountId);

    @EntityGraph(attributePaths = {"team", "worker", "vehicle"})
    @Query("""
            select entry from LedgerEntry entry
            where entry.municipality.id = :municipalityId
              and (:teamId is null or entry.team.id = :teamId)
              and entry.createdAt >= :from and entry.createdAt < :to
            order by entry.createdAt desc, entry.id desc
            """)
    Page<LedgerEntry> findForMunicipality(
            @Param("municipalityId") Long municipalityId,
            @Param("teamId") Long teamId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    List<LedgerEntry> findByReservation_IdAndTypeOrderByIdAsc(
            Long reservationId, pt.ua.MovingTree.enums.LedgerEntryType type);
}
