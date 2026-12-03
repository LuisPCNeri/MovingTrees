package pt.ua.MovingTree.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
class VehicleBookableListingIT extends PostgresIntegrationTest {
    @Autowired
    private VehicleRepository vehicleRepository;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Bookable listing excludes deactivated and unavailable vehicles")
    void bookableListingExcludesDeactivatedAndUnavailableVehicles() {
        long municipalityId = municipality(jdbc, "vehicle-bookable-listing");
        long typeId = vehicleType(municipalityId, "bookable-listing-type");
        long hubId = hub(municipalityId, "bookable-listing-hub");
        vehicle("VH-BOOKABLE", typeId, hubId, municipalityId, "AVAILABLE", true, false);
        vehicle("VH-DEACTIVATED", typeId, hubId, municipalityId, "AVAILABLE", false, false);
        vehicle("VH-MAINTENANCE", typeId, hubId, municipalityId, "MAINTENANCE", true, false);
        vehicle("VH-DELETED", typeId, hubId, municipalityId, "AVAILABLE", true, true);

        List<String> serials = vehicleRepository
                .findAll(VehicleSpecifications.bookableInMunicipality(municipalityId))
                .stream()
                .map(Vehicle::getUniqueSerial)
                .sorted()
                .toList();

        assertEquals(List.of("VH-BOOKABLE"), serials);
    }

    private long vehicleType(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, name, municipalityId);
    }

    private long hub(long municipalityId, String code) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, code, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, code);
    }

    private void vehicle(
            String serial, long typeId, long hubId, long municipalityId, String status, boolean active, boolean deleted) {
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, active, deleted, municipality_id)
                values (?, ?, ?, ?, ?, ?, ?)
                """, serial, typeId, hubId, status, active, deleted, municipalityId);
    }
}
