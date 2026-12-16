package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.CreateVehicleRequest;
import pt.ua.MovingTree.dtos.TransferVehicleRequest;
import pt.ua.MovingTree.dtos.UpdateVehicleRequest;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
@DisplayName("Hub occupancy alert lifecycle integration tests")
class OccupancyAlertLifecycleServiceIT extends PostgresIntegrationTest {
    @Autowired
    private VehicleService vehicleService;
    @Autowired
    private OccupancyAlertRepository occupancyAlertRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;
    @MockitoBean
    private CallerGuard callerGuard;

    @Test
    @DisplayName("SC-06 raises minimum, clears on transfer and raises maximum at the sixth vehicle")
    @Requirement("MT-34")
    void raisesMinimumClearsOnTransferAndRaisesMaximumAtSixthVehicle() {
        long municipalityId = municipality(jdbc, "sc06-occupancy-alert");
        long vehicleTypeId = vehicleType(municipalityId, "sc06-occupancy-alert-type");
        long targetHubId = hubWithLimits(
                municipalityId, "SC-06 Parque Central", 2, 5);
        long sourceHubId = hub(municipalityId, "SC-06 source hub");
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityId);

        vehicleService.register(new CreateVehicleRequest(
                "SC06-TARGET-1", vehicleTypeId, targetHubId));

        OccupancyAlert minimum = activeAlert(targetHubId, OccupancyLimitType.MINIMUM);
        assertNotNull(minimum);
        assertNotNull(minimum.getRaisedAt());
        assertNull(minimum.getClearedAt());
        assertEquals(1, occupancy(targetHubId));

        long sourceVehicleId = vehicleService.register(new CreateVehicleRequest(
                "SC06-SOURCE-1", vehicleTypeId, sourceHubId)).id();
        vehicleService.transfer(sourceVehicleId, new TransferVehicleRequest(targetHubId));
        entityManager.flush();

        assertEquals(2, occupancy(targetHubId));
        assertTrue(occupancyAlertRepository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(
                        targetHubId, OccupancyLimitType.MINIMUM)
                .isEmpty());
        OccupancyAlert cleared = occupancyAlertRepository.findById(minimum.getId()).orElseThrow();
        assertNotNull(cleared.getClearedAt());
        assertFalse(cleared.getClearedAt().isBefore(cleared.getRaisedAt()));

        for (int index = 3; index <= 5; index++) {
            vehicleService.register(new CreateVehicleRequest(
                    "SC06-TARGET-" + index, vehicleTypeId, targetHubId));
        }

        assertEquals(5, occupancy(targetHubId));
        assertTrue(occupancyAlertRepository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(
                        targetHubId, OccupancyLimitType.MAXIMUM)
                .isEmpty());

        vehicleService.register(new CreateVehicleRequest(
                "SC06-TARGET-6", vehicleTypeId, targetHubId));
        entityManager.flush();

        assertEquals(6, occupancy(targetHubId));
        OccupancyAlert maximum = activeAlert(targetHubId, OccupancyLimitType.MAXIMUM);
        assertNotNull(maximum);
        assertNotNull(maximum.getRaisedAt());
        assertNull(maximum.getClearedAt());

        List<OccupancyAlert> history =
                occupancyAlertRepository.findByHub_IdOrderByRaisedAtAscIdAsc(targetHubId);
        assertEquals(2, history.size());
        assertEquals(List.of(OccupancyLimitType.MINIMUM, OccupancyLimitType.MAXIMUM),
                history.stream().map(OccupancyAlert::getLimitType).toList());
        assertEquals(minimum.getId(), history.getFirst().getId());
        assertNotNull(history.getFirst().getClearedAt());
        assertNull(history.get(1).getClearedAt());
    }

    @Test
    @DisplayName("Updating a vehicle hub recalculates source and target occupancy alerts")
    @Requirement({"MT-33", "MT-34"})
    void updatingVehicleHubRecalculatesSourceAndTargetOccupancyAlerts() {
        long municipalityId = municipality(jdbc, "sc06-occupancy-update");
        long vehicleTypeId = vehicleType(municipalityId, "sc06-occupancy-update-type");
        long sourceHubId = hubWithLimits(municipalityId, "SC-06 update source", 2, 5);
        long targetHubId = hubWithLimits(municipalityId, "SC-06 update target", 1, 1);
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityId);

        long sourceVehicleId = vehicleService.register(new CreateVehicleRequest(
                "SC06-UPDATE-SOURCE-1", vehicleTypeId, sourceHubId)).id();
        vehicleService.register(new CreateVehicleRequest(
                "SC06-UPDATE-SOURCE-2", vehicleTypeId, sourceHubId));
        vehicleService.register(new CreateVehicleRequest(
                "SC06-UPDATE-TARGET-1", vehicleTypeId, targetHubId));
        entityManager.flush();

        assertNull(activeAlert(sourceHubId, OccupancyLimitType.MINIMUM));
        assertNull(activeAlert(targetHubId, OccupancyLimitType.MAXIMUM));

        vehicleService.update(sourceVehicleId, new UpdateVehicleRequest(
                "SC06-UPDATE-SOURCE-1", vehicleTypeId, targetHubId, VehicleStatus.AVAILABLE));
        entityManager.flush();

        assertEquals(1, occupancy(sourceHubId));
        assertEquals(2, occupancy(targetHubId));
        assertNotNull(activeAlert(sourceHubId, OccupancyLimitType.MINIMUM));
        assertNotNull(activeAlert(targetHubId, OccupancyLimitType.MAXIMUM));
    }

    @Test
    @DisplayName("Soft-deleting a vehicle recalculates occupancy and raises a minimum alert")
    @Requirement("MT-34")
    void softDeletingVehicleRecalculatesOccupancyAndRaisesMinimumAlert() {
        long municipalityId = municipality(jdbc, "sc06-occupancy-delete");
        long vehicleTypeId = vehicleType(municipalityId, "sc06-occupancy-delete-type");
        long hubId = hubWithLimits(municipalityId, "SC-06 delete hub", 1, 5);
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityId);

        long vehicleId = vehicleService.register(new CreateVehicleRequest(
                "SC06-DELETE-1", vehicleTypeId, hubId)).id();
        entityManager.flush();

        assertNull(activeAlert(hubId, OccupancyLimitType.MINIMUM));

        vehicleService.delete(vehicleId);
        entityManager.flush();

        assertEquals(1, jdbc.queryForObject(
                "select count(*) from vehicle where hub_id = ?", Integer.class, hubId));
        assertEquals(0, occupancy(hubId));
        assertNotNull(activeAlert(hubId, OccupancyLimitType.MINIMUM));
    }

    private OccupancyAlert activeAlert(long hubId, OccupancyLimitType limitType) {
        return occupancyAlertRepository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(hubId, limitType)
                .orElse(null);
    }

    private int occupancy(long hubId) {
        return jdbc.queryForObject(
                "select count(*) from vehicle where hub_id = ? and deleted = false",
                Integer.class,
                hubId);
    }

    private long vehicleType(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, name, municipalityId);
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long hubWithLimits(
            long municipalityId, String name, int minOccupancy, int maxOccupancy) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude, min_occupancy, max_occupancy)
                values (?, ?, 0, 0, ?, ?) returning id
                """, Long.class, municipalityId, name, minOccupancy, maxOccupancy);
    }
}
