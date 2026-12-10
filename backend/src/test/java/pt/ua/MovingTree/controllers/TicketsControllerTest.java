package pt.ua.MovingTree.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.FieldProblemReportRequest;
import pt.ua.MovingTree.dtos.TicketPhotoContent;
import pt.ua.MovingTree.dtos.AssignMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.AdvanceMaintenanceTicketStatusRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.dtos.MaintenanceTicketDetailsResponse;
import pt.ua.MovingTree.dtos.MaintenanceTicketEventResponse;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.dtos.RecordMaintenanceInterventionRequest;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.TicketPhotoNotFoundException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketNotFoundException;
import pt.ua.MovingTree.exceptions.MaintenanceTicketConflictException;
import pt.ua.MovingTree.exceptions.TechnicianNotFoundException;
import pt.ua.MovingTree.services.MaintenanceTicketCreationService;
import pt.ua.MovingTree.services.MaintenanceTicketQueryService;
import pt.ua.MovingTree.services.MaintenanceTicketAssignmentService;
import pt.ua.MovingTree.services.MaintenanceTicketStatusService;
import pt.ua.MovingTree.services.MaintenanceInterventionService;
import pt.ua.MovingTree.services.MaintenanceInterventionQueryService;
import pt.ua.MovingTree.services.FieldProblemReportService;
import pt.ua.MovingTree.services.MaintenanceTicketPhotoQueryService;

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
    @MockitoBean
    private MaintenanceTicketAssignmentService assignmentService;
    @MockitoBean
    private MaintenanceTicketStatusService statusService;
    @MockitoBean
    private MaintenanceInterventionService interventionService;
    @MockitoBean
    private MaintenanceInterventionQueryService interventionQueryService;
    @MockitoBean
    private FieldProblemReportService reportService;
    @MockitoBean
    private MaintenanceTicketPhotoQueryService photoQueryService;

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
    @DisplayName("POST /tickets/reports accepts a multipart report")
    void submitsMultipartReport() throws Exception {
        when(reportService.submit(any(FieldProblemReportRequest.class), any())).thenReturn(
                new MaintenanceTicketResponse(
                        42L, 10L, "MT-001", "other", "MEDIUM", Instant.parse("2030-01-01T18:00:00Z"),
                        null, MaintenanceTicketStatus.OPEN, "FIELD_REPORT", null, null, null,
                        Instant.parse("2030-01-01T10:00:00Z"), "The rear brake is loose", 17L, "Paulo Worker"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/tickets/reports")
                        .file(new MockMultipartFile("photo", "brake.png", "image/png", new byte[] {1}))
                        .param("vehicleId", "10")
                        .param("description", "The rear brake is loose"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/tickets/42"))
                .andExpect(jsonPath("$.source").value("FIELD_REPORT"))
                .andExpect(jsonPath("$.reporterName").value("Paulo Worker"));
    }

    @Test
    @DisplayName("Rejects a field report without a description and identifies the field")
    @Requirement("MT-47")
    void rejectsReportWithoutDescription() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/tickets/reports")
                        .param("vehicleId", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.description").exists());

        verifyNoInteractions(reportService);
    }

    @Test
    @DisplayName("POST /tickets/reports returns 403 to a caller without field-worker access")
    void rejectsUnauthorizedFieldReport() throws Exception {
        when(reportService.submit(any(FieldProblemReportRequest.class), any()))
                .thenThrow(new ForbiddenOperationException("Only field workers can create reservations"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/tickets/reports")
                        .param("vehicleId", "10")
                        .param("description", "The rear brake is loose"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /tickets/{id}/photo returns the stored photo")
    void returnsTicketPhoto() throws Exception {
        when(photoQueryService.getPhoto(42L)).thenReturn(new TicketPhotoContent(
                new byte[] {1, 2, 3}, "image/png"));

        mockMvc.perform(get("/tickets/42/photo"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().contentType("image/png"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().bytes(new byte[] {1, 2, 3}))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    @DisplayName("GET /tickets/{id}/photo returns 404 when no photo is available")
    void returns404WhenPhotoIsMissing() throws Exception {
        when(photoQueryService.getPhoto(42L)).thenThrow(new TicketPhotoNotFoundException(42L));

        mockMvc.perform(get("/tickets/42/photo"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /tickets/{id}/photo returns 403 to an unauthorized caller")
    void rejectsUnauthorizedPhotoViewer() throws Exception {
        when(photoQueryService.getPhoto(42L))
                .thenThrow(new ForbiddenOperationException("Only ticket staff can view ticket photos"));

        mockMvc.perform(get("/tickets/42/photo"))
                .andExpect(status().isForbidden());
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

    @Test
    @DisplayName("GET /tickets/{id} returns ticket details with complete history")
    void returnsTicketDetailsWithHistory() throws Exception {
        var ticket = new MaintenanceTicketResponse(
                42L, 10L, "MT-001", "brake_failure", "HIGH", Instant.parse("2030-01-01T18:00:00Z"),
                23L, MaintenanceTicketStatus.IN_PROGRESS, "MANUAL", Instant.parse("2030-01-01T11:00:00Z"),
                null, null, Instant.parse("2030-01-01T10:00:00Z"));
        var history = new MaintenanceTicketEventResponse(
                51L, MaintenanceTicketEventType.CREATED, 17L, "André", null, MaintenanceTicketStatus.OPEN,
                null, null, Instant.parse("2030-01-01T10:00:00Z"));
        when(queryService.getById(42L)).thenReturn(new MaintenanceTicketDetailsResponse(ticket, java.util.List.of(history)));

        mockMvc.perform(get("/tickets/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.id").value(42))
                .andExpect(jsonPath("$.ticket.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].eventType").value("CREATED"))
                .andExpect(jsonPath("$.history[0].actorName").value("André"));
    }

    @Test
    @DisplayName("GET /tickets/{id} returns 404 for a ticket outside the caller's municipality")
    void returns404ForUnavailableTicket() throws Exception {
        when(queryService.getById(42L)).thenThrow(new MaintenanceTicketNotFoundException(42L));

        mockMvc.perform(get("/tickets/42"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /tickets/{id}/assign returns 200 after assignment")
    void assignsTicket() throws Exception {
        when(assignmentService.assign(42L, new AssignMaintenanceTicketRequest(31L))).thenReturn(
                new MaintenanceTicketResponse(
                        42L, 10L, "MT-001", "brake_failure", "HIGH", Instant.parse("2030-01-01T18:00:00Z"),
                        31L, MaintenanceTicketStatus.OPEN, "MANUAL", null, null, null,
                        Instant.parse("2030-01-01T10:00:00Z")));

        mockMvc.perform(patch("/tickets/42/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"technicianId":31}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").value(31));
    }

    @Test
    @DisplayName("PATCH /tickets/{id}/assign returns 404 for an unavailable technician")
    void returns404ForMissingTechnician() throws Exception {
        when(assignmentService.assign(42L, new AssignMaintenanceTicketRequest(31L)))
                .thenThrow(new TechnicianNotFoundException(31L));

        mockMvc.perform(patch("/tickets/42/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"technicianId":31}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("PATCH /tickets/{id}/assign returns 409 for a closed ticket")
    void returns409ForClosedTicket() throws Exception {
        when(assignmentService.assign(42L, new AssignMaintenanceTicketRequest(31L)))
                .thenThrow(new MaintenanceTicketConflictException("Closed maintenance tickets cannot be assigned"));

        mockMvc.perform(patch("/tickets/42/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"technicianId":31}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("PATCH /tickets/{id}/status returns 200 after a valid transition")
    void advancesTicketStatus() throws Exception {
        when(statusService.advance(42L, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.IN_PROGRESS)))
                .thenReturn(new MaintenanceTicketResponse(
                        42L, 10L, "MT-001", "brake_failure", "HIGH", Instant.parse("2030-01-01T18:00:00Z"),
                        31L, MaintenanceTicketStatus.IN_PROGRESS, "MANUAL", Instant.parse("2030-01-01T11:00:00Z"),
                        null, null, Instant.parse("2030-01-01T10:00:00Z")));

        mockMvc.perform(patch("/tickets/42/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_PROGRESS"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.startedAt").isNotEmpty());
    }

    @Test
    @DisplayName("PATCH /tickets/{id}/status returns 409 for an invalid transition")
    void rejectsInvalidStatusTransition() throws Exception {
        when(statusService.advance(42L, new AdvanceMaintenanceTicketStatusRequest(MaintenanceTicketStatus.CLOSED)))
                .thenThrow(new MaintenanceTicketConflictException("Ticket cannot move from OPEN to CLOSED"));

        mockMvc.perform(patch("/tickets/42/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"CLOSED"}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("GET /tickets/{id}/interventions returns the interventions in order")
    void listsInterventions() throws Exception {
        Instant first = Instant.parse("2030-01-01T12:00:00Z");
        Instant second = Instant.parse("2030-01-01T13:00:00Z");
        when(interventionQueryService.list(42L)).thenReturn(java.util.List.of(
                new MaintenanceInterventionResponse(
                        61L, 42L, 10L, MaintenanceInterventionType.INSPECTION,
                        null, 23L, "Paulo Worker", first),
                new MaintenanceInterventionResponse(
                        62L, 42L, 10L, MaintenanceInterventionType.REPAIR,
                        "Replaced the brake pad", 23L, "Paulo Worker", second)));

        mockMvc.perform(get("/tickets/42/interventions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(61))
                .andExpect(jsonPath("$[0].type").value("INSPECTION"))
                .andExpect(jsonPath("$[1].id").value(62))
                .andExpect(jsonPath("$[1].notes").value("Replaced the brake pad"));
    }

    @Test
    @DisplayName("GET /tickets/{id}/interventions returns 403 for an unauthorized caller")
    void rejectsUnauthorizedInterventionList() throws Exception {
        when(interventionQueryService.list(42L))
                .thenThrow(new ForbiddenOperationException(
                        "Only fleet operators or assigned technicians can view ticket interventions"));

        mockMvc.perform(get("/tickets/42/interventions"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /tickets/{id}/interventions returns 404 for an unavailable ticket")
    void returns404ForUnavailableInterventionList() throws Exception {
        when(interventionQueryService.list(42L))
                .thenThrow(new MaintenanceTicketNotFoundException(42L));

        mockMvc.perform(get("/tickets/42/interventions"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /tickets/{id}/interventions returns 201 Created")
    void recordsIntervention() throws Exception {
        Instant performedAt = Instant.parse("2030-01-01T12:00:00Z");
        when(interventionService.record(eq(42L), any(RecordMaintenanceInterventionRequest.class)))
                .thenReturn(new MaintenanceInterventionResponse(
                        61L, 42L, 10L, MaintenanceInterventionType.REPAIR,
                        "Replaced the brake pad", 23L, "Paulo Worker", performedAt));

        mockMvc.perform(post("/tickets/42/interventions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"REPAIR","notes":"Replaced the brake pad"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        "Location", "http://localhost/tickets/42/interventions/61"))
                .andExpect(jsonPath("$.id").value(61))
                .andExpect(jsonPath("$.ticketId").value(42))
                .andExpect(jsonPath("$.type").value("REPAIR"))
                .andExpect(jsonPath("$.notes").value("Replaced the brake pad"))
                .andExpect(jsonPath("$.performedByName").value("Paulo Worker"))
                .andExpect(jsonPath("$.performedAt").value(performedAt.toString()));
    }

    @Test
    @DisplayName("POST /tickets/{id}/interventions rejects a repair without notes")
    void rejectsRepairWithoutNotes() throws Exception {
        mockMvc.perform(post("/tickets/42/interventions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"REPAIR","notes":" "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.repairNotesPresent").exists());

        verifyNoInteractions(interventionService);
    }

    @Test
    @DisplayName("POST /tickets/{id}/interventions returns 403 for a caller without technician access")
    void rejectsUnauthorizedIntervention() throws Exception {
        when(interventionService.record(eq(42L), any(RecordMaintenanceInterventionRequest.class)))
                .thenThrow(new ForbiddenOperationException(
                        "Only active technicians can record interventions"));

        mockMvc.perform(post("/tickets/42/interventions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"INSPECTION"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /tickets/{id}/interventions returns 404 for an unavailable ticket")
    void returns404ForUnavailableInterventionTicket() throws Exception {
        when(interventionService.record(eq(42L), any(RecordMaintenanceInterventionRequest.class)))
                .thenThrow(new MaintenanceTicketNotFoundException(42L));

        mockMvc.perform(post("/tickets/42/interventions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"BATTERY_REPLACEMENT"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /tickets/{id}/interventions returns 409 for a closed ticket")
    void returns409ForClosedInterventionTicket() throws Exception {
        when(interventionService.record(eq(42L), any(RecordMaintenanceInterventionRequest.class)))
                .thenThrow(new MaintenanceTicketConflictException(
                        "Closed maintenance tickets cannot receive interventions"));

        mockMvc.perform(post("/tickets/42/interventions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"INSPECTION"}
                                """))
                .andExpect(status().isConflict());
    }
}
