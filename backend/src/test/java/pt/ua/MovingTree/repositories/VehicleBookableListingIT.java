package pt.ua.MovingTree.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.InvalidDataAccessApiUsageException;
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
        long typeId = vehicleType(municipalityId, "bookable-listing-type", 120, 80);
        long hubId = hub(municipalityId, "bookable-listing-hub");
        vehicle("VH-BOOKABLE", typeId, hubId, municipalityId, "AVAILABLE", true, false, null, false);
        vehicle("VH-DEACTIVATED", typeId, hubId, municipalityId, "AVAILABLE", false, false, null, false);
        vehicle("VH-MAINTENANCE", typeId, hubId, municipalityId, "MAINTENANCE", true, false, null, false);
        vehicle("VH-PENDING-MAINT", typeId, hubId, municipalityId, "AVAILABLE", true, false, null, true);
        vehicle("VH-DELETED", typeId, hubId, municipalityId, "AVAILABLE", true, true, null, false);

        List<String> serials = vehicleRepository
                .findAll(VehicleSpecifications.bookableInMunicipality(municipalityId))
                .stream()
                .map(Vehicle::getUniqueSerial)
                .sorted()
                .toList();

        assertEquals(List.of("VH-BOOKABLE"), serials);
    }

    @Test
    @DisplayName("SC-07 dataset supports all filter combinations and excludes unsuitable vehicles")
    void sc07DatasetSupportsAllFilterCombinations() {
        long municipalityId = municipality(jdbc, "sc07-municipality");
        long otherMunicipalityId = municipality(jdbc, "sc07-other-municipality");

        long parqueCentralId = hub(municipalityId, "Parque Central");
        long estacaoSulId = hub(municipalityId, "Estação Sul");
        long otherHubId = hub(otherMunicipalityId, "Other Hub");

        long eBikeTypeId = vehicleType(municipalityId, "SC07 E-Bike", 15, 40);
        long cargoBikeTypeId = vehicleType(municipalityId, "SC07 Cargo Bike", 60, 48);
        long tricycleTypeId = vehicleType(municipalityId, "SC07 Tricycle", 80, 35);
        long otherTypeId = vehicleType(otherMunicipalityId, "SC07 Other Type", 100, 90);

        vehicle("EB-80", eBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 80.0, false);
        vehicle("CB-60", cargoBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 60.0, false);
        vehicle("TR-MAINT", tricycleTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 90.0, true);
        vehicle("EB-18", eBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 18.0, false);
        vehicle("CB-NO-BAT", cargoBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, null, false);
        vehicle("CB-SUL", cargoBikeTypeId, estacaoSulId, municipalityId, "AVAILABLE", true, false, 85.0, false);
        vehicle("CB-RESERVED", cargoBikeTypeId, parqueCentralId, municipalityId, "RESERVED", true, false, 95.0, false);
        vehicle("CB-OTHER-MUNI", otherTypeId, otherHubId, otherMunicipalityId, "AVAILABLE", true, false, 95.0, false);

        assertEquals(
                List.of("CB-60", "CB-NO-BAT", "CB-SUL", "EB-18", "EB-80"),
                serials(new BookableVehicleFilter(municipalityId, null, null, null, null, null)));

        assertEquals(
                List.of("CB-60", "EB-80"),
                serials(new BookableVehicleFilter(municipalityId, parqueCentralId, null, null, null, 25.0)));

        assertEquals(
                List.of("CB-60"),
                serials(new BookableVehicleFilter(
                        municipalityId, parqueCentralId, cargoBikeTypeId, null, null, 25.0)));

        assertEquals(
                List.of("EB-80"),
                serials(new BookableVehicleFilter(municipalityId, null, eBikeTypeId, null, null, 25.0)));

        assertEquals(
                List.of("CB-60"),
                serials(new BookableVehicleFilter(municipalityId, parqueCentralId, null, 50, 30, 25.0)));

        assertEquals(
                List.of("CB-60", "CB-NO-BAT", "CB-SUL"),
                serials(new BookableVehicleFilter(municipalityId, null, null, 50, null, null)));

        assertEquals(
                List.of("CB-60", "CB-NO-BAT", "CB-SUL"),
                serials(new BookableVehicleFilter(municipalityId, null, null, null, 45, null)));

        assertEquals(
                List.of("CB-60", "CB-SUL", "EB-80"),
                serials(new BookableVehicleFilter(municipalityId, null, null, null, null, 60.0)));

        assertEquals(
                List.of("CB-SUL", "EB-80"),
                serials(new BookableVehicleFilter(municipalityId, null, null, null, null, 60.1)));

        assertEquals(
                List.of("CB-60"),
                serials(new BookableVehicleFilter(
                        municipalityId, parqueCentralId, cargoBikeTypeId, 60, 48, 60.0)));
    }

    @Test
    @DisplayName("Returns empty for unmatched filters or cross-municipality resources and rejects invalid filters")
    void handlesUnmatchedFiltersAndRejectsInvalidFilters() {
        long municipalityId = municipality(jdbc, "sc07-failures");
        long otherMunicipalityId = municipality(jdbc, "sc07-failures-other");
        long hubId = hub(municipalityId, "Failures Hub");
        long otherHubId = hub(otherMunicipalityId, "Other Failures Hub");
        long typeId = vehicleType(municipalityId, "Failures Type", 40, 30);
        long otherTypeId = vehicleType(otherMunicipalityId, "Other Failures Type", 40, 30);

        vehicle("VH-VALID", typeId, hubId, municipalityId, "AVAILABLE", true, false, 70.0, false);

        assertEquals(List.of(), serials(new BookableVehicleFilter(municipalityId, otherHubId, null, null, null, null)));
        assertEquals(List.of(), serials(new BookableVehicleFilter(municipalityId, null, otherTypeId, null, null, null)));
        assertEquals(List.of(), serials(new BookableVehicleFilter(municipalityId, hubId, null, 120, null, null)));
        assertEquals(List.of(), serials(new BookableVehicleFilter(municipalityId, hubId, null, null, 100, null)));
        assertEquals(List.of(), serials(new BookableVehicleFilter(municipalityId, hubId, null, null, null, 95.0)));

        InvalidDataAccessApiUsageException nullFilterException = assertThrows(
                InvalidDataAccessApiUsageException.class, () -> vehicleRepository.findBookable(null));
        assertInstanceOf(IllegalArgumentException.class, nullFilterException.getCause());
        assertThrows(IllegalArgumentException.class,
                () -> vehicleRepository.findBookable(new BookableVehicleFilter(0L, null, null, null, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> vehicleRepository.findBookable(
                        new BookableVehicleFilter(municipalityId, null, null, -10, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> vehicleRepository.findBookable(
                        new BookableVehicleFilter(municipalityId, null, null, null, null, 105.0)));
    }

    private List<String> serials(BookableVehicleFilter filter) {
        return vehicleRepository.findBookable(filter)
                .stream()
                .map(Vehicle::getUniqueSerial)
                .toList();
    }

    private long vehicleType(long municipalityId, String name, int maxLoad, int autonomy) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, ?, ?, ?) returning id
                """, Long.class, name, maxLoad, autonomy, municipalityId);
    }

    private long hub(long municipalityId, String code) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, code);
    }

    private void vehicle(
            String serial,
            long typeId,
            long hubId,
            long municipalityId,
            String status,
            boolean active,
            boolean deleted,
            Double batteryPercent,
            boolean pendingMaintenance) {
        jdbc.update("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    municipality_id, battery_percent, pending_maintenance
                )
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, serial, typeId, hubId, status, active, deleted, municipalityId, batteryPercent, pendingMaintenance);
    }
}
