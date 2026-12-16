package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleStatusEvent;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleStatusTransitionException;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleStatusEventRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
class VehicleLifecycleServiceIT extends PostgresIntegrationTest {
    @Autowired
    private VehicleLifecycleService lifecycleService;
    @Autowired
    private VehicleRepository vehicleRepository;
    @Autowired
    private VehicleStatusEventRepository statusEventRepository;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Stores one status event for every accepted lifecycle change")
    @Requirement("MT-32")
    void storesOneStatusEventForEveryAcceptedLifecycleChange() {
        long vehicleId = createVehicle("vehicle-lifecycle-accepted");
        Vehicle vehicle = vehicleRepository.findById(vehicleId).orElseThrow();

        lifecycleService.recordInitialStatus(vehicle, "Vehicle registered");
        lifecycleService.changeStatus(vehicle, VehicleStatus.RESERVED, "Reserved");
        lifecycleService.changeStatus(vehicle, VehicleStatus.IN_USE, "Trip started");
        lifecycleService.changeStatus(vehicle, VehicleStatus.AVAILABLE, "Trip ended");
        lifecycleService.changeStatus(vehicle, VehicleStatus.MAINTENANCE, "Maintenance requested");
        lifecycleService.changeStatus(vehicle, VehicleStatus.OUT_OF_SERVICE, "Vehicle retired");

        List<VehicleStatusEvent> history =
                statusEventRepository.findByVehicle_IdOrderByOccurredAtAscIdAsc(vehicleId);

        assertEquals(6, history.size());
        assertNull(history.getFirst().getFromStatus());
        assertEquals(Arrays.asList(
                null,
                VehicleStatus.AVAILABLE,
                VehicleStatus.RESERVED,
                VehicleStatus.IN_USE,
                VehicleStatus.AVAILABLE,
                VehicleStatus.MAINTENANCE),
                history.stream().map(VehicleStatusEvent::getFromStatus).toList());
        assertEquals(List.of(
                VehicleStatus.AVAILABLE,
                VehicleStatus.RESERVED,
                VehicleStatus.IN_USE,
                VehicleStatus.AVAILABLE,
                VehicleStatus.MAINTENANCE,
                VehicleStatus.OUT_OF_SERVICE),
                history.stream().map(VehicleStatusEvent::getToStatus).toList());
        assertEquals(List.of(
                "Vehicle registered",
                "Reserved",
                "Trip started",
                "Trip ended",
                "Maintenance requested",
                "Vehicle retired"),
                history.stream().map(VehicleStatusEvent::getReason).toList());
        assertEquals(VehicleStatus.OUT_OF_SERVICE, vehicle.getStatus());
    }

    @Test
    @DisplayName("Rejects a direct return from maintenance to available without storing an event")
    @Requirement("MT-32")
    void rejectsMaintenanceToAvailableWithoutStoringAnEvent() {
        long vehicleId = createVehicle("vehicle-lifecycle-rejected");
        Vehicle vehicle = vehicleRepository.findById(vehicleId).orElseThrow();
        lifecycleService.recordInitialStatus(vehicle, "Vehicle registered");
        lifecycleService.changeStatus(vehicle, VehicleStatus.MAINTENANCE, "Maintenance requested");
        vehicleRepository.flush();
        int eventsBefore = eventCount(vehicleId);

        InvalidVehicleStatusTransitionException exception = assertThrows(
                InvalidVehicleStatusTransitionException.class,
                () -> lifecycleService.changeStatus(vehicle, VehicleStatus.AVAILABLE, "Invalid return"));

        assertEquals("Invalid vehicle status transition: MAINTENANCE -> AVAILABLE", exception.getMessage());
        assertEquals(eventsBefore, eventCount(vehicleId));
        assertEquals("MAINTENANCE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, vehicleId));
    }

    private long createVehicle(String suffix) {
        long municipalityId = municipality(jdbc, suffix + "-municipality");
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, suffix + "-type", municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix + "-hub");
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix + "-vehicle", typeId, hubId, municipalityId);
    }

    private int eventCount(long vehicleId) {
        return jdbc.queryForObject(
                "select count(*) from vehicle_status_event where vehicle_id = ?",
                Integer.class,
                vehicleId);
    }
}
