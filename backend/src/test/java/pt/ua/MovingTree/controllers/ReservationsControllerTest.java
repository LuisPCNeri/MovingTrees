package pt.ua.MovingTree.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.dtos.StartImmediateReservationRequest;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.services.ReservationService;

@WebMvcTest(controllers = ReservationsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Reservations controller MockMvc tests")
class ReservationsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationService reservationService;

    @Test
    @DisplayName("POST /reservations/immediate returns 201 Created when immediate use starts")
    void immediateReturns201() throws Exception {
        Instant startAt = Instant.parse("2030-01-01T10:00:00Z");
        Instant endAt = Instant.parse("2030-01-01T10:45:00Z");
        ReservationResponse response = new ReservationResponse(
                42L,
                ReservationStatus.CONFIRMED,
                10L,
                5L,
                2L,
                "Cargo Bike",
                "MT-CB-01",
                "Central Hub",
                startAt,
                endAt,
                startAt.plusSeconds(900),
                120,
                25,
                15,
                startAt);
        when(reservationService.startImmediate(new StartImmediateReservationRequest(10L, 45)))
                .thenReturn(response);

        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":45}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.vehicleId").value(10))
                .andExpect(jsonPath("$.startAt").value(startAt.toString()))
                .andExpect(jsonPath("$.endAt").value(endAt.toString()))
                .andExpect(jsonPath("$.pickupDeadline").value(startAt.plusSeconds(900).toString()));
    }

    @Test
    @DisplayName("POST /reservations/immediate returns 409 Conflict when vehicle is already reserved")
    void immediateReturns409OnConflict() throws Exception {
        when(reservationService.startImmediate(any(StartImmediateReservationRequest.class)))
                .thenThrow(new ReservationConflictException());

        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":45}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Vehicle already has a reservation for the requested period"));
    }

    @Test
    @DisplayName("POST /reservations/immediate returns 422 Unprocessable Entity when a rule is violated")
    void immediateReturns422OnRuleViolation() throws Exception {
        when(reservationService.startImmediate(any(StartImmediateReservationRequest.class)))
                .thenThrow(new ReservationRuleViolationException(
                        "Maximum duration", "period exceeds 120 minutes"));

        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":180}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Maximum duration rule violated: period exceeds 120 minutes"));
    }

    @Test
    @DisplayName("POST /reservations/immediate returns 400 Bad Request for non-positive duration")
    void immediateReturns400ForInvalidInput() throws Exception {
        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.durationMinutes").exists());

        verifyNoInteractions(reservationService);
    }

    @Test
    @DisplayName("POST /reservations/immediate returns 403 Forbidden for unauthorized callers")
    void immediateReturns403ForForbiddenCaller() throws Exception {
        when(reservationService.startImmediate(any(StartImmediateReservationRequest.class)))
                .thenThrow(new ForbiddenOperationException("Only field workers can reserve vehicles"));

        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":45}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /reservations/immediate returns 404 Not Found when vehicle does not exist")
    void immediateReturns404ForMissingVehicle() throws Exception {
        when(reservationService.startImmediate(any(StartImmediateReservationRequest.class)))
                .thenThrow(new VehicleNotFoundException(10L));

        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":45}
                                """))
                .andExpect(status().isNotFound());
    }
}
