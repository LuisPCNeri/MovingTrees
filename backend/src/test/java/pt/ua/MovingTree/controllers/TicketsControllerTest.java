package pt.ua.MovingTree.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.services.MaintenanceTicketCreationService;
import pt.ua.MovingTree.services.MaintenanceTicketQueryService;

@WebMvcTest(controllers = TicketsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Tickets controller MockMvc tests")
class TicketsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MaintenanceTicketCreationService creationService;
    @MockitoBean
    private MaintenanceTicketQueryService queryService;

    @Test
    @DisplayName("POST /tickets returns 201 Created for a valid ticket")
    void createsTicketWith201() throws Exception {
        Instant deadline = Instant.parse("2030-01-01T18:00:00Z");
        when(creationService.create(any(CreateMaintenanceTicketRequest.class))).thenReturn(
                new MaintenanceTicketResponse(
                        42L, 10L, "MT-001", "brake_failure", "HIGH", deadline, null,
                        MaintenanceTicketStatus.OPEN, "MANUAL", null, null, null, Instant.parse("2030-01-01T10:00:00Z")));

        mockMvc.perform(post("/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"type":"brake_failure","severity":"HIGH"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/tickets/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.deadline").value(deadline.toString()));
    }

    @Test
    @DisplayName("POST /tickets returns 400 Bad Request for invalid ticket details")
    void rejectsInvalidTicketRequest() throws Exception {
        mockMvc.perform(post("/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"type":"unknown_fault","severity":"HIGH"}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(creationService);
    }

    @Test
    @DisplayName("POST /tickets returns 403 Forbidden for a caller without operator access")
    void rejectsUnauthorizedCaller() throws Exception {
        when(creationService.create(any(CreateMaintenanceTicketRequest.class)))
                .thenThrow(new ForbiddenOperationException("Only fleet operators can access this operation"));

        mockMvc.perform(post("/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":10,"type":"brake_failure","severity":"HIGH"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /tickets returns a paged result")
    void listsTicketsWithPaging() throws Exception {
        when(queryService.list(eq(1), eq(5), any(), any(), any(), any(), any()))
                .thenReturn(new PagedResponse<>(java.util.List.of(), 1, 5, 0, 0));

        mockMvc.perform(get("/tickets").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.content.length()").value(0));
    }
}
