package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.FleetStatusCountResponse;
import pt.ua.MovingTree.dtos.FleetSummaryResponse;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
class FleetSummaryServiceIT extends PostgresIntegrationTest {
    @Autowired
    private FleetSummaryService service;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Counts caller municipality and honours activation filter while excluding deleted vehicles")
    void countsOnlyCallerMunicipality() {
        long municipalityA = municipality(jdbc, "fleet-summary-isolation-a");
        long municipalityB = municipality(jdbc, "fleet-summary-isolation-b");
        long typeA = vehicleType(municipalityA, "fleet-summary-isolation-a-type");
        long typeB = vehicleType(municipalityB, "fleet-summary-isolation-b-type");
        long hubA = hub(municipalityA, "fleet-summary-isolation-a-hub");
        long hubB = hub(municipalityB, "fleet-summary-isolation-b-hub");
        vehicle("FLEET-ISOLATION-A-AVAILABLE", typeA, hubA, municipalityA, "AVAILABLE", true, false);
        vehicle("FLEET-ISOLATION-A-DEACTIVATED", typeA, hubA, municipalityA, "AVAILABLE", false, false);
        vehicle("FLEET-ISOLATION-A-MAINTENANCE", typeA, hubA, municipalityA, "MAINTENANCE", true, false);
        vehicle("FLEET-ISOLATION-A-DELETED", typeA, hubA, municipalityA, "AVAILABLE", true, true);
        vehicle("FLEET-ISOLATION-B-AVAILABLE-1", typeB, hubB, municipalityB, "AVAILABLE", true, false);
        vehicle("FLEET-ISOLATION-B-AVAILABLE-2", typeB, hubB, municipalityB, "AVAILABLE", true, false);
        vehicle("FLEET-ISOLATION-B-MAINTENANCE", typeB, hubB, municipalityB, "MAINTENANCE", true, false);
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityA);

        FleetSummaryResponse all = service.summary(null, null, null);
        FleetSummaryResponse activeOnly = service.summary(null, null, true);
        FleetSummaryResponse inactiveOnly = service.summary(null, null, false);

        assertEquals(List.of(2L, 0L, 0L, 1L, 0L), counts(all));
        assertEquals(List.of(1L, 0L, 0L, 1L, 0L), counts(activeOnly));
        assertEquals(List.of(1L, 0L, 0L, 0L, 0L), counts(inactiveOnly));
    }

    @Test
    @DisplayName("Applies hub and status filters within the caller municipality")
    void appliesHubAndStatusFilters() {
        long municipalityId = municipality(jdbc, "fleet-summary-filters");
        long typeId = vehicleType(municipalityId, "fleet-summary-filters-type");
        long hubA = hub(municipalityId, "fleet-summary-filters-hub-a");
        long hubB = hub(municipalityId, "fleet-summary-filters-hub-b");
        vehicle("FLEET-SUMMARY-FILTER-AVAILABLE-1", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-SUMMARY-FILTER-AVAILABLE-2", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-SUMMARY-FILTER-MAINTENANCE", typeId, hubA, municipalityId, "MAINTENANCE", true, false);
        vehicle("FLEET-SUMMARY-FILTER-RESERVED", typeId, hubB, municipalityId, "RESERVED", true, false);
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityId);

        FleetSummaryResponse byHub = service.summary(hubA, null, null);
        FleetSummaryResponse byStatus = service.summary(null, VehicleStatus.AVAILABLE, null);
        FleetSummaryResponse byHubAndStatus = service.summary(hubA, VehicleStatus.AVAILABLE, null);

        assertEquals(List.of(2L, 0L, 0L, 1L, 0L), counts(byHub));
        assertEquals(List.of(2L, 0L, 0L, 0L, 0L), counts(byStatus));
        assertEquals(List.of(2L, 0L, 0L, 0L, 0L), counts(byHubAndStatus));
    }

    private List<Long> counts(FleetSummaryResponse response) {
        return response.counts().stream().map(FleetStatusCountResponse::count).toList();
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
            String serial,
            long typeId,
            long hubId,
            long municipalityId,
            String status,
            boolean active,
            boolean deleted) {
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, active, deleted, municipality_id)
                values (?, ?, ?, ?, ?, ?, ?)
                """, serial, typeId, hubId, status, active, deleted, municipalityId);
    }
}
