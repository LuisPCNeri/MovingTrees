package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MunicipalRuleTeamVehicleTypeRepository {
    private final JdbcTemplate jdbc;

    public MunicipalRuleTeamVehicleTypeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Set<Long> findRestrictedTypeIds(Long ruleVersionId, Long teamId) {
        return Set.copyOf(jdbc.queryForList("""
                select vehicle_type_id from municipal_rule_team_vehicle_type
                where rule_version_id = ? and team_id = ?
                """, Long.class, ruleVersionId, teamId));
    }

    public List<Long> findRestrictedTypeIds(Long ruleVersionId, Long teamId, Long municipalityId) {
        return jdbc.queryForList("""
                select vehicle_type_id from municipal_rule_team_vehicle_type
                where rule_version_id = ? and team_id = ? and municipality_id = ?
                order by vehicle_type_id
                """, Long.class, ruleVersionId, teamId, municipalityId);
    }

    public List<TeamRestriction> findAllForVersion(Long ruleVersionId) {
        Map<Long, List<Long>> byTeam = new LinkedHashMap<>();
        jdbc.query("""
                select team_id, vehicle_type_id from municipal_rule_team_vehicle_type
                where rule_version_id = ?
                order by team_id, vehicle_type_id
                """, (org.springframework.jdbc.core.RowCallbackHandler) result ->
                        byTeam.computeIfAbsent(result.getLong("team_id"), ignored -> new ArrayList<>())
                                .add(result.getLong("vehicle_type_id")), ruleVersionId);
        return byTeam.entrySet().stream()
                .map(entry -> new TeamRestriction(entry.getKey(), List.copyOf(entry.getValue())))
                .toList();
    }

    public List<TeamRestriction> findLegacyRestrictions(Long municipalityId) {
        Map<Long, List<Long>> byTeam = new LinkedHashMap<>();
        jdbc.query("""
                select team_id, vehicle_type_id from team_vehicle_type_restriction
                where municipality_id = ?
                order by team_id, vehicle_type_id
                """, (org.springframework.jdbc.core.RowCallbackHandler) result ->
                        byTeam.computeIfAbsent(result.getLong("team_id"), ignored -> new ArrayList<>())
                                .add(result.getLong("vehicle_type_id")), municipalityId);
        return byTeam.entrySet().stream()
                .map(entry -> new TeamRestriction(entry.getKey(), List.copyOf(entry.getValue())))
                .toList();
    }

    @Transactional
    public void replaceForVersion(Long ruleVersionId, Long municipalityId, List<TeamRestriction> restrictions) {
        for (TeamRestriction restriction : restrictions) {
            for (Long vehicleTypeId : restriction.vehicleTypeIds()) {
                jdbc.update("""
                        insert into municipal_rule_team_vehicle_type
                            (rule_version_id, municipality_id, team_id, vehicle_type_id)
                        values (?, ?, ?, ?)
                        """, ruleVersionId, municipalityId, restriction.teamId(), vehicleTypeId);
            }
        }
    }

    @Transactional
    public void replaceLegacyCurrent(Long municipalityId, List<TeamRestriction> restrictions) {
        jdbc.update("delete from team_vehicle_type_restriction where municipality_id = ?", municipalityId);
        for (TeamRestriction restriction : restrictions) {
            for (Long vehicleTypeId : restriction.vehicleTypeIds()) {
                jdbc.update("""
                        insert into team_vehicle_type_restriction
                            (municipality_id, team_id, vehicle_type_id)
                        values (?, ?, ?)
                        """, municipalityId, restriction.teamId(), vehicleTypeId);
            }
        }
    }

    public record TeamRestriction(Long teamId, List<Long> vehicleTypeIds) {
    }
}
