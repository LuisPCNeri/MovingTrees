package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.VehicleStatusHistoryResponse;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
class VehicleStatusHistoryServiceIT extends PostgresIntegrationTest {
    @Autowired
    private VehicleStatusHistoryService historyService;
    @Autowired
    private VehicleLifecycleService lifecycleService;
    @Autowired
    private VehicleRepository vehicleRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;
    @MockitoBean
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Keeps the full history after trips and maintenance with stable pagination")
    void keepsFullHistoryAfterTripsAndMaintenance() {
        long municipalityId = municipality(jdbc, "status-history-trips");
        long vehicleId = createVehicle(municipalityId, "status-history-trips-vehicle");
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityId);
        Vehicle vehicle = vehicleRepository.findById(vehicleId).orElseThrow();

        lifecycleService.recordInitialStatus(vehicle, "Vehicle registered");
        lifecycleService.changeStatus(vehicle, VehicleStatus.RESERVED, "Reserved");
        lifecycleService.changeStatus(vehicle, VehicleStatus.IN_USE, "Trip started");
        lifecycleService.changeStatus(vehicle, VehicleStatus.AVAILABLE, "Trip ended");
        lifecycleService.changeStatus(vehicle, VehicleStatus.MAINTENANCE, "Maintenance requested");
        lifecycleService.changeStatus(vehicle, VehicleStatus.OUT_OF_SERVICE, "Vehicle retired");
        entityManager.flush();

        PagedResponse<VehicleStatusHistoryResponse> firstPage = historyService.list(vehicleId, 0, 4);
        PagedResponse<VehicleStatusHistoryResponse> secondPage = historyService.list(vehicleId, 1, 4);

        assertEquals(6, firstPage.totalElements());
        assertEquals(2, firstPage.totalPages());
        assertEquals(List.of(
                "Vehicle registered",
                "Reserved",
                "Trip started",
                "Trip ended"),
                firstPage.content().stream().map(VehicleStatusHistoryResponse::reason).toList());
        assertEquals(List.of(
                "Maintenance requested",
                "Vehicle retired"),
                secondPage.content().stream().map(VehicleStatusHistoryResponse::reason).toList());
        assertNull(firstPage.content().getFirst().fromStatus());
        assertEquals(VehicleStatus.AVAILABLE, firstPage.content().getFirst().toStatus());
        assertEquals(VehicleStatus.OUT_OF_SERVICE, secondPage.content().get(1).toStatus());
    }

    @Test
    @DisplayName("Returns history for a soft-deleted vehicle")
    void returnsHistoryForSoftDeletedVehicle() {
        long municipalityId = municipality(jdbc, "status-history-soft-deleted");
        long vehicleId = createVehicle(municipalityId, "status-history-soft-deleted-vehicle");
        when(callerGuard.requireFleetOperator()).thenReturn(municipalityId);
        Vehicle vehicle = vehicleRepository.findById(vehicleId).orElseThrow();
        lifecycleService.recordInitialStatus(vehicle, "Vehicle registered");
        lifecycleService.changeStatus(vehicle, VehicleStatus.MAINTENANCE, "Maintenance requested");
        lifecycleService.changeStatus(vehicle, VehicleStatus.OUT_OF_SERVICE, "Vehicle retired");
        entityManager.flush();
        jdbc.update("update vehicle set deleted = true where id = ?", vehicleId);

        PagedResponse<VehicleStatusHistoryResponse> history = historyService.list(vehicleId, 0, 20);

        assertEquals(3, history.totalElements());
        assertEquals(List.of(
                "Vehicle registered",
                "Maintenance requested",
                "Vehicle retired"),
                history.content().stream().map(VehicleStatusHistoryResponse::reason).toList());
    }

    private long createVehicle(long municipalityId, String suffix) {
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, suffix + "-type", municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, code, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix + "-hub");
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix, typeId, hubId, municipalityId);
    }
}
