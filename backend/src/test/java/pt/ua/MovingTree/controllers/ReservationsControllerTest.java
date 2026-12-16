package pt.ua.MovingTree.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.dtos.ReservationStatusHistoryResponse;
import pt.ua.MovingTree.dtos.StartImmediateReservationRequest;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.services.ReservationCancellationService;
import pt.ua.MovingTree.services.ReservationCreationService;
import pt.ua.MovingTree.services.ReservationQueryService;
import pt.ua.MovingTree.services.ReservationStatusHistoryService;

@WebMvcTest(controllers = ReservationsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Reservations controller MockMvc tests")
class ReservationsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationCreationService creationService;
    @MockitoBean
    private ReservationCancellationService cancellationService;
    @MockitoBean
    private ReservationQueryService reservationQueryService;
    @MockitoBean
    private ReservationStatusHistoryService statusHistoryService;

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
        when(creationService.startImmediate(new StartImmediateReservationRequest(10L, 45)))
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
        when(creationService.startImmediate(any(StartImmediateReservationRequest.class)))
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
        when(creationService.startImmediate(any(StartImmediateReservationRequest.class)))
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

        verifyNoInteractions(creationService);
    }

    @Test
    @DisplayName("POST /reservations/immediate returns 403 Forbidden for unauthorized callers")
    void immediateReturns403ForForbiddenCaller() throws Exception {
        when(creationService.startImmediate(any(StartImmediateReservationRequest.class)))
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
        when(creationService.startImmediate(any(StartImmediateReservationRequest.class)))
                .thenThrow(new VehicleNotFoundException(10L));

        mockMvc.perform(post("/reservations/immediate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"durationMinutes":45}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /reservations/{id} returns 200 with reservation details")
    void getByIdReturns200() throws Exception {
        Instant startAt = Instant.parse("2030-01-01T10:00:00Z");
        Instant endAt = Instant.parse("2030-01-01T11:00:00Z");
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
        when(reservationQueryService.getById(42L)).thenReturn(response);

        mockMvc.perform(get("/reservations/{id}", 42L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.vehicleId").value(10))
                .andExpect(jsonPath("$.userId").value(5))
                .andExpect(jsonPath("$.teamId").value(2))
                .andExpect(jsonPath("$.vehicleName").value("Cargo Bike"))
                .andExpect(jsonPath("$.vehicleCode").value("MT-CB-01"))
                .andExpect(jsonPath("$.hubName").value("Central Hub"))
                .andExpect(jsonPath("$.startAt").value(startAt.toString()))
                .andExpect(jsonPath("$.endAt").value(endAt.toString()))
                .andExpect(jsonPath("$.pickupDeadline").value(startAt.plusSeconds(900).toString()))
                .andExpect(jsonPath("$.createdAt").value(startAt.toString()));
    }

    @Test
    @DisplayName("GET /reservations/{id} returns 403 when caller is forbidden")
    void getByIdReturns403() throws Exception {
        when(reservationQueryService.getById(42L))
                .thenThrow(new ForbiddenOperationException("You do not have permission to view this reservation"));

        mockMvc.perform(get("/reservations/{id}", 42L))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /reservations/{id} returns 404 when reservation is not found")
    void getByIdReturns404() throws Exception {
        when(reservationQueryService.getById(42L)).thenThrow(new ReservationNotFoundException(42L));

        mockMvc.perform(get("/reservations/{id}", 42L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Reservation not found: 42"));
    }

    @Test
    @DisplayName("GET /reservations/{id} returns 400 when id is malformed")
    void getByIdReturns400OnMalformedId() throws Exception {
        mockMvc.perform(get("/reservations/{id}", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        verifyNoInteractions(reservationQueryService);
    }

    @Test
    @DisplayName("GET /reservations returns 200 with paged caller reservations and filters")
    void listMineReturns200() throws Exception {
        Instant startAt = Instant.parse("2030-01-01T10:00:00Z");
        Instant endAt = Instant.parse("2030-01-01T11:00:00Z");
        Instant from = Instant.parse("2030-01-01T09:00:00Z");
        Instant to = Instant.parse("2030-01-01T12:00:00Z");
        ReservationResponse item = new ReservationResponse(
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
        when(reservationQueryService.listMine(ReservationStatus.CONFIRMED, from, to, 0, 10))
                .thenReturn(new PagedResponse<>(List.of(item), 0, 10, 1, 1));

        mockMvc.perform(get("/reservations")
                        .param("status", "CONFIRMED")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(42))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /reservations returns 400 on invalid paging")
    void listMineReturns400OnInvalidPaging() throws Exception {
        when(reservationQueryService.listMine(null, null, null, -1, 20))
                .thenThrow(new InvalidPagingException("page must be greater than or equal to 0"));

        mockMvc.perform(get("/reservations").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("page must be greater than or equal to 0"));
    }

    @Test
    @DisplayName("GET /reservations returns 400 when the period filter is invalid")
    void listMineReturns400OnInvalidPeriod() throws Exception {
        Instant from = Instant.parse("2030-01-01T12:00:00Z");
        Instant to = Instant.parse("2030-01-01T09:00:00Z");
        when(reservationQueryService.listMine(null, from, to, 0, 20))
                .thenThrow(new InvalidReservationPeriodException("Reservation period from must be before to"));

        mockMvc.perform(get("/reservations")
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Reservation period from must be before to"));
    }

    @Test
    @DisplayName("GET /reservations returns 403 for unauthorized caller")
    void listMineReturns403() throws Exception {
        when(reservationQueryService.listMine(null, null, null, 0, 20))
                .thenThrow(new ForbiddenOperationException(
                        "Only reservation owners or fleet operators can view reservations"));

        mockMvc.perform(get("/reservations"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /reservations returns 400 when startAt is in the past")
    void createReturns400WhenStartInPast() throws Exception {
        when(creationService.create(any()))
                .thenThrow(new InvalidReservationPeriodException("Reservation startAt cannot be in the past"));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"startAt":"2020-01-01T10:00:00Z","endAt":"2020-01-01T11:00:00Z"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Reservation startAt cannot be in the past"));
    }

    @Test
    @DisplayName("GET /reservations/{id}/history returns 200 with paged status events")
    void historyReturns200() throws Exception {
        Instant occurredAt = Instant.parse("2030-01-01T10:05:00Z");
        ReservationStatusHistoryResponse event = new ReservationStatusHistoryResponse(
                7L, ReservationStatus.CANCELLED, occurredAt);
        when(statusHistoryService.list(42L, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(event), 0, 20, 1, 1));

        mockMvc.perform(get("/reservations/{id}/history", 42L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.content[0].occurredAt").value(occurredAt.toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /reservations/{id}/history returns 404 when the reservation is missing")
    void historyReturns404() throws Exception {
        when(statusHistoryService.list(99L, 0, 20))
                .thenThrow(new ReservationNotFoundException(99L));

        mockMvc.perform(get("/reservations/{id}/history", 99L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Reservation not found: 99"));
    }

    @Test
    @DisplayName("GET /reservations/{id}/history returns 403 for an unauthorized caller")
    void historyReturns403() throws Exception {
        when(statusHistoryService.list(42L, 0, 20))
                .thenThrow(new ForbiddenOperationException(
                        "Only reservation owners or fleet operators can view reservations"));

        mockMvc.perform(get("/reservations/{id}/history", 42L))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /reservations/{id}/history returns 400 on invalid paging")
    void historyReturns400OnInvalidPaging() throws Exception {
        when(statusHistoryService.list(42L, -1, 20))
                .thenThrow(new InvalidPagingException("page must be greater than or equal to 0"));

        mockMvc.perform(get("/reservations/{id}/history", 42L).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("page must be greater than or equal to 0"));
    }
}
