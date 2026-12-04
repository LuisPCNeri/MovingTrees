package pt.ua.MovingTree.repositories;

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
}
