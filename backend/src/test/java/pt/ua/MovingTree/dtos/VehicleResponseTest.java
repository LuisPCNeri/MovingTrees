package pt.ua.MovingTree.dtos;

import java.util.List;
import java.util.Set;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.VehicleStatus;

class VehicleResponseTest {
    @Test
    @DisplayName("Maps vehicle details including type characteristics")
    void mapsVehicleDetailsIncludingTypeCharacteristics() {
        Municipality municipality = new Municipality("Lisbon");
        ReflectionTestUtils.setField(municipality, "id", 3L);
        Hub hub = new Hub(municipality, "Central Hub", 0, 0);
        ReflectionTestUtils.setField(hub, "id", 5L);
        VehicleType type = new VehicleType("E-Scooter X1", 500, 120, 80, municipality);
        ReflectionTestUtils.setField(type, "id", 1L);
        Vehicle vehicle = new Vehicle("VH-2024-001", type, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 11L);

        VehicleResponse response = VehicleResponse.from(
                vehicle, Set.of(VehicleActivationBlocker.ACTIVE_FAULT, VehicleActivationBlocker.INSUFFICIENT_BATTERY));

        assertEquals(11L, response.id());
        assertEquals("VH-2024-001", response.uniqueSerial());
        assertEquals(VehicleStatus.AVAILABLE, response.status());
        assertEquals(true, response.active());
        assertEquals(5L, response.hub().id());
        assertEquals("Central Hub", response.hub().name());
        assertEquals(1L, response.type().id());
        assertEquals("E-Scooter X1", response.type().name());
        assertEquals(500, response.type().batteryCapacity());
        assertEquals(120, response.type().maxLoad());
        assertEquals(80, response.type().autonomy());
        assertEquals(3L, response.municipality().id());
        assertEquals("Lisbon", response.municipality().name());
        assertEquals(
                List.of(VehicleActivationBlocker.INSUFFICIENT_BATTERY, VehicleActivationBlocker.ACTIVE_FAULT),
                response.unavailableReasons());
    }

    @Test
    @DisplayName("Has no unavailability reasons when nothing blocks the vehicle")
    void hasNoUnavailabilityReasonsWhenNothingBlocksTheVehicle() {
        Municipality municipality = new Municipality("Lisbon");
        VehicleType type = new VehicleType("E-Scooter X1", 500, 120, 80, municipality);
        Vehicle vehicle = new Vehicle("VH-2024-002", type, null, VehicleStatus.AVAILABLE, municipality);

        assertEquals(List.of(), VehicleResponse.from(vehicle, Set.of()).unavailableReasons());
    }
}
