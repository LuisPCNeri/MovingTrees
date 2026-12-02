package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.VehicleType;

class VehicleTypeResponseTest {
    @Test
    @DisplayName("Maps vehicle type and municipality fields")
    void mapsVehicleTypeAndMunicipalityFields() {
        Municipality municipality = new Municipality("DTO municipality");
        ReflectionTestUtils.setField(municipality, "id", 12L);
        VehicleType vehicleType = new VehicleType("E-Scooter", 500, 120, 80, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 34L);

        VehicleTypeResponse response = VehicleTypeResponse.from(vehicleType);

        assertEquals(34L, response.id());
        assertEquals("E-Scooter", response.name());
        assertEquals(500, response.batteryCapacity());
        assertEquals(120, response.maxLoad());
        assertEquals(80, response.autonomy());
        assertEquals(12L, response.municipalityId());
    }
}
