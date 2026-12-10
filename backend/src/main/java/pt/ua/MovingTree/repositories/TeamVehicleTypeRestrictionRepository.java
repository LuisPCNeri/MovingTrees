package pt.ua.MovingTree.repositories;

import java.util.HashSet;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TeamVehicleTypeRestrictionRepository {
    private final JdbcTemplate jdbc;

    public TeamVehicleTypeRestrictionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isRestricted(Long municipalityId, Long teamId, Long vehicleTypeId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (
                    select 1 from team_vehicle_type_restriction
                    where municipality_id = ? and team_id = ? and vehicle_type_id = ?
                )
                """, Boolean.class, municipalityId, teamId, vehicleTypeId));
    }

    public boolean isRestricted(Long municipalityId, Long teamId, Long vehicleTypeId, Long ruleVersionId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (
                    select 1 from municipal_rule_team_vehicle_type
                    where municipality_id = ? and team_id = ? and vehicle_type_id = ? and rule_version_id = ?
                )
                """, Boolean.class, municipalityId, teamId, vehicleTypeId, ruleVersionId));
    }

    public Set<Long> findRestrictedVehicleTypeIds(Long municipalityId, Long teamId) {
        return new HashSet<>(jdbc.queryForList("""
                select vehicle_type_id from team_vehicle_type_restriction
                where municipality_id = ? and team_id = ?
                """, Long.class, municipalityId, teamId));
    }

    public Set<Long> findRestrictedVehicleTypeIds(Long municipalityId, Long teamId, Long ruleVersionId) {
        return new HashSet<>(jdbc.queryForList("""
                select vehicle_type_id from municipal_rule_team_vehicle_type
                where municipality_id = ? and team_id = ? and rule_version_id = ?
                """, Long.class, municipalityId, teamId, ruleVersionId));
    }
}
