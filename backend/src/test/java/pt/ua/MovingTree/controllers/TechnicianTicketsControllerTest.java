package pt.ua.MovingTree.controllers;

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
import pt.ua.MovingTree.dtos.TechnicianTicketResponse;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.TechnicianTicketQueryService;

@WebMvcTest(controllers = TechnicianTicketsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Technician tickets controller MockMvc tests")
class TechnicianTicketsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TechnicianTicketQueryService queryService;

    @Test
    @DisplayName("GET /technician/tickets returns the technician queue")
    void listsAssignedTickets() throws Exception {
        when(queryService.listMyTickets()).thenReturn(List.of(new TechnicianTicketResponse(
                42L,
                "brake_failure",
                MaintenanceTicketSeverity.HIGH,
                Instant.parse("2030-01-01T10:00:00Z"),
                MaintenanceTicketStatus.OPEN,
                10L,
                "MT-CB-01",
                5L,
                "Parque Central")));

        mockMvc.perform(get("/technician/tickets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(42))
                .andExpect(jsonPath("$[0].type").value("brake_failure"))
                .andExpect(jsonPath("$[0].severity").value("HIGH"))
                .andExpect(jsonPath("$[0].vehicleSerial").value("MT-CB-01"))
                .andExpect(jsonPath("$[0].hubName").value("Parque Central"));
    }

    @Test
    @DisplayName("GET /technician/tickets returns 403 when caller is not a field technician")
    void rejectsNonTechnicianCaller() throws Exception {
        when(queryService.listMyTickets()).thenThrow(new ForbiddenOperationException(
                "Only field technicians can access their maintenance queue"));

        mockMvc.perform(get("/technician/tickets"))
                .andExpect(status().isForbidden());
    }
}
