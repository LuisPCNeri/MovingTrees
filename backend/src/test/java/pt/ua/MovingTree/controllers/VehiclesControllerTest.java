package pt.ua.MovingTree.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.BookedIntervalResponse;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityLogResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityResponse;
import pt.ua.MovingTree.enums.AvailabilityStatus;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.services.VehicleAvailabilityLogService;
import pt.ua.MovingTree.services.VehicleAvailabilityService;
import pt.ua.MovingTree.services.VehicleMaintenanceHistoryService;
import pt.ua.MovingTree.services.VehicleService;
import pt.ua.MovingTree.services.VehicleStatusHistoryService;
import pt.ua.MovingTree.services.telemetry.TelemetryHistoryService;

@WebMvcTest(controllers = VehiclesController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Vehicles controller MockMvc tests")
class VehiclesControllerTest {
    private static final Instant FROM = Instant.parse("2030-01-01T09:00:00Z");
    private static final Instant TO = Instant.parse("2030-01-01T17:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VehicleService vehicleService;
    @MockitoBean
    private VehicleStatusHistoryService statusHistoryService;
    @MockitoBean
    private VehicleAvailabilityService availabilityService;
    @MockitoBean
    private VehicleAvailabilityLogService availabilityLogService;
    @MockitoBean
    private VehicleMaintenanceHistoryService maintenanceHistoryService;
    @MockitoBean
    private TelemetryHistoryService telemetryHistoryService;

    @Test
    @DisplayName("GET /vehicles/{id}/availability-log returns 200 with ordered entries")
    void availabilityLogReturns200() throws Exception {
        Instant blockedAt = Instant.parse("2030-01-01T08:00:00Z");
        Instant recoveredAt = Instant.parse("2030-01-01T09:00:00Z");
        when(availabilityLogService.list(10L, 0, 20)).thenReturn(new PagedResponse<>(
                List.of(
                        new VehicleAvailabilityLogResponse(1L, AvailabilityStatus.AVAILABLE,
                                AvailabilityStatus.UNAVAILABLE, "Vehicle unavailable: insufficient battery",
                                blockedAt),
                        new VehicleAvailabilityLogResponse(2L, AvailabilityStatus.UNAVAILABLE,
                                AvailabilityStatus.AVAILABLE, "Telemetry BATTERY", recoveredAt)),
                0, 20, 2, 1));

        mockMvc.perform(get("/vehicles/{id}/availability-log", 10L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].toStatus").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.content[1].toStatus").value("AVAILABLE"));
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability-log returns 404 for a missing vehicle")
    void availabilityLogReturns404ForMissingVehicle() throws Exception {
        when(availabilityLogService.list(10L, 0, 20)).thenThrow(new VehicleNotFoundException(10L));

        mockMvc.perform(get("/vehicles/{id}/availability-log", 10L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Vehicle not found: 10"));
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 200 with booked intervals")
    void availabilityReturns200() throws Exception {
        Instant bookedStart = Instant.parse("2030-01-01T10:00:00Z");
        Instant bookedEnd = Instant.parse("2030-01-01T12:00:00Z");
        when(availabilityService.getAvailability(10L, FROM, TO)).thenReturn(
                new VehicleAvailabilityResponse(
                        10L, FROM, TO, List.of(new BookedIntervalResponse(bookedStart, bookedEnd))));

        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleId").value(10))
                .andExpect(jsonPath("$.from").value(FROM.toString()))
                .andExpect(jsonPath("$.to").value(TO.toString()))
                .andExpect(jsonPath("$.bookedIntervals.length()").value(1))
                .andExpect(jsonPath("$.bookedIntervals[0].startAt").value(bookedStart.toString()))
                .andExpect(jsonPath("$.bookedIntervals[0].endAt").value(bookedEnd.toString()));
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 200 with empty intervals when vehicle is free")
    void availabilityReturns200Empty() throws Exception {
        when(availabilityService.getAvailability(10L, FROM, TO))
                .thenReturn(new VehicleAvailabilityResponse(10L, FROM, TO, List.of()));

        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedIntervals.length()").value(0));
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 400 when range is invalid")
    void availabilityReturns400OnInvalidRange() throws Exception {
        when(availabilityService.getAvailability(eq(10L), any(Instant.class), any(Instant.class)))
                .thenThrow(new InvalidReservationPeriodException("Availability from must be before to"));

        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", TO.toString())
                        .param("to", FROM.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Availability from must be before to"));
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 400 when from or to is missing")
    void availabilityReturns400WhenParameterMissing() throws Exception {
        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", FROM.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Missing required parameter: to"));

        verifyNoInteractions(availabilityService);
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 400 when timestamp or vehicle id is malformed")
    void availabilityReturns400OnMalformedParameters() throws Exception {
        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", "not-a-timestamp")
                        .param("to", TO.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        mockMvc.perform(get("/vehicles/{id}/availability", "abc")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        verifyNoInteractions(availabilityService);
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 403 for unauthorized callers")
    void availabilityReturns403ForForbiddenCaller() throws Exception {
        when(availabilityService.getAvailability(10L, FROM, TO))
                .thenThrow(new ForbiddenOperationException("Only field workers can access vehicle availability"));

        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /vehicles/{id}/availability returns 404 when vehicle does not exist")
    void availabilityReturns404ForMissingVehicle() throws Exception {
        when(availabilityService.getAvailability(10L, FROM, TO))
                .thenThrow(new VehicleNotFoundException(10L));

        mockMvc.perform(get("/vehicles/{id}/availability", 10L)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /vehicles/{id}/maintenance-history returns recorded interventions")
    void maintenanceHistoryReturnsInterventions() throws Exception {
        when(maintenanceHistoryService.list(10L, 0, 20)).thenReturn(new PagedResponse<>(
                List.of(new MaintenanceInterventionResponse(
                        61L, 42L, 10L, MaintenanceInterventionType.BATTERY_REPLACEMENT,
                        "Swapped the battery", 23L, "Paulo Worker", FROM)),
                0, 20, 1, 1));

        mockMvc.perform(get("/vehicles/{id}/maintenance-history", 10L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].ticketId").value(42))
                .andExpect(jsonPath("$.content[0].type").value("BATTERY_REPLACEMENT"))
                .andExpect(jsonPath("$.content[0].performedByName").value("Paulo Worker"));
    }
}
