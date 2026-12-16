package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.TripChargesResponse;
import pt.ua.MovingTree.dtos.TripResponse;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.TripNotFoundException;
import pt.ua.MovingTree.services.TripService;
import pt.ua.MovingTree.services.TripLifecycleService;

@WebMvcTest(controllers = TripsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Trips controller MockMvc tests")
class TripsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TripService tripService;
    @MockitoBean
    private TripLifecycleService lifecycleService;

    @Test
    @DisplayName("GET /trips returns a paginated trip list")
    void returnsTripList() throws Exception {
        Instant start = Instant.parse("2030-01-02T10:00:00Z");
        TripResponse trip = new TripResponse(3L, TripStatus.ACTIVE, 8L, "Cargo Bike", "MT-CB-08",
                4L, "Parque Central", start, start.plusSeconds(3_600), new BigDecimal("10.00"),
                BigDecimal.ZERO, new BigDecimal("10.00"));
        when(tripService.listMine(null, null, null, null, 0, 20))
                .thenReturn(new PagedResponse<>(List.of(trip), 0, 20, 1, 1));

        mockMvc.perform(get("/trips"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(3))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.content[0].hubId").value(4))
                .andExpect(jsonPath("$.content[0].depositCharge").value(10.0))
                .andExpect(jsonPath("$.content[0].totalCharge").value(10.0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /trips returns 400 for malformed dates")
    void rejectsMalformedDate() throws Exception {
        mockMvc.perform(get("/trips").param("from", "not-an-instant"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tripService);
    }

    @Test
    @DisplayName("GET /trips returns 400 when from is not before to")
    void rejectsReversedDates() throws Exception {
        when(tripService.listMine(null, Instant.parse("2030-01-02T00:00:00Z"),
                Instant.parse("2030-01-01T00:00:00Z"), null, 0, 20))
                .thenThrow(new InvalidReservationPeriodException("Trip period from must be before to"));

        mockMvc.perform(get("/trips")
                        .param("from", "2030-01-02T00:00:00Z")
                        .param("to", "2030-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /trips/{id}/charges returns separate charge amounts and total")
    void returnsTripCharges() throws Exception {
        when(tripService.getCharges(42L)).thenReturn(new TripChargesResponse(
                42L, new BigDecimal("12.50"), new BigDecimal("3.25"), new BigDecimal("15.75")));

        mockMvc.perform(get("/trips/42/charges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripId").value(42))
                .andExpect(jsonPath("$.deposit").value(12.5))
                .andExpect(jsonPath("$.overtime").value(3.25))
                .andExpect(jsonPath("$.total").value(15.75));
    }

    @Test
    @DisplayName("GET /trips/{id}/charges returns 403 when caller cannot view the trip")
    void rejectsForbiddenTripCharges() throws Exception {
        when(tripService.getCharges(42L))
                .thenThrow(new ForbiddenOperationException("You do not have permission to view this trip"));

        mockMvc.perform(get("/trips/42/charges"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /trips/{id}/charges returns 404 when trip is missing")
    void returns404ForMissingTripCharges() throws Exception {
        when(tripService.getCharges(999L)).thenThrow(new TripNotFoundException(999L));

        mockMvc.perform(get("/trips/999/charges"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Trip not found: 999"));
    }
}
