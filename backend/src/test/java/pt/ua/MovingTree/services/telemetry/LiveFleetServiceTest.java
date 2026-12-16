package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class LiveFleetServiceTest {
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private CallerGuard callerGuard;

    @InjectMocks
    private LiveFleetService service;

    @Test
    @DisplayName("Maps the latest vehicle telemetry state to the live fleet response")
    void mapsLatestVehicleState() {
        Municipality municipality = new Municipality("Lisbon");
        VehicleType type = new VehicleType("E-Scooter", 500, 100, 60, municipality);
        Hub hub = new Hub(municipality, "Central Hub", 38.7, -9.1);
        Vehicle vehicle = new Vehicle("MT-1", type, hub, VehicleStatus.AVAILABLE, municipality);
        vehicle.updateTelemetryBattery(42);
        vehicle.updateTelemetryLocation(38.7, -9.1, "central-hub", false);
        vehicle.updateTelemetryLock(true);
        vehicle.updateTelemetryFault("brake_failure", "critical");
        vehicle.markTelemetrySeen(Instant.parse("2026-01-01T00:00:00Z"), TelemetryEventType.FAULT);
        when(callerGuard.requireFleetOperator()).thenReturn(1L);
        when(vehicleRepository.findAllByMunicipality_IdAndDeletedFalseOrderByUniqueSerialAsc(1L))
                .thenReturn(List.of(vehicle));

        List<LiveVehicleResponse> response = service.liveFleet();

        assertEquals(1, response.size());
        assertEquals("MT-1", response.get(0).uniqueSerial());
        assertEquals(42.0, response.get(0).batteryPercent());
        assertEquals("central-hub", response.get(0).gpsHubId());
        assertEquals(true, response.get(0).locked());
        assertEquals("brake_failure", response.get(0).lastFaultType());
        assertEquals(TelemetryEventType.FAULT, response.get(0).lastEventType());
        verify(callerGuard).requireFleetOperator();
    }
}
