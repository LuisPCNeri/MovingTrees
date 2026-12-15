package pt.ua.MovingTree.controllers;

import java.net.URI;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import pt.ua.MovingTree.dtos.CreateMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.FieldProblemReportRequest;
import pt.ua.MovingTree.dtos.TicketPhotoContent;
import pt.ua.MovingTree.dtos.AssignMaintenanceTicketRequest;
import pt.ua.MovingTree.dtos.AdvanceMaintenanceTicketStatusRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.dtos.MaintenanceTicketDetailsResponse;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.dtos.RecordMaintenanceInterventionRequest;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.security.Permission;
import pt.ua.MovingTree.security.RequiresPermission;
import pt.ua.MovingTree.services.MaintenanceTicketCreationService;
import pt.ua.MovingTree.services.MaintenanceTicketQueryService;
import pt.ua.MovingTree.services.MaintenanceTicketAssignmentService;
import pt.ua.MovingTree.services.MaintenanceTicketStatusService;
import pt.ua.MovingTree.services.MaintenanceInterventionService;
import pt.ua.MovingTree.services.MaintenanceInterventionQueryService;
import pt.ua.MovingTree.services.FieldProblemReportService;
import pt.ua.MovingTree.services.MaintenanceTicketPhotoQueryService;

@RestController
@RequestMapping("/tickets")
public class TicketsController {
    private final MaintenanceTicketCreationService creationService;
    private final MaintenanceTicketQueryService queryService;
    private final MaintenanceTicketAssignmentService assignmentService;
    private final MaintenanceTicketStatusService statusService;
    private final MaintenanceInterventionService interventionService;
    private final MaintenanceInterventionQueryService interventionQueryService;
    private final FieldProblemReportService reportService;
    private final MaintenanceTicketPhotoQueryService photoQueryService;

    public TicketsController(
            MaintenanceTicketCreationService creationService,
            MaintenanceTicketQueryService queryService,
            MaintenanceTicketAssignmentService assignmentService,
            MaintenanceTicketStatusService statusService,
            MaintenanceInterventionService interventionService,
            MaintenanceInterventionQueryService interventionQueryService,
            FieldProblemReportService reportService,
            MaintenanceTicketPhotoQueryService photoQueryService) {
        this.creationService = creationService;
        this.queryService = queryService;
        this.assignmentService = assignmentService;
        this.statusService = statusService;
        this.interventionService = interventionService;
        this.interventionQueryService = interventionQueryService;
        this.reportService = reportService;
        this.photoQueryService = photoQueryService;
    }

    @GetMapping
    @RequiresPermission(Permission.TICKET_MANAGE)
    public PagedResponse<MaintenanceTicketResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) MaintenanceTicketStatus status,
            @RequestParam(required = false) MaintenanceTicketSeverity severity,
            @RequestParam(required = false) Long vehicleId,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) Boolean overdue) {
        return queryService.list(page, size, status, severity, vehicleId, assigneeId, overdue);
    }

    @GetMapping("/{id}")
    @RequiresPermission(Permission.TICKET_MANAGE)
    public MaintenanceTicketDetailsResponse getById(@PathVariable Long id) {
        return queryService.getById(id);
    }

    @PatchMapping("/{id}/assign")
    @RequiresPermission(Permission.TICKET_MANAGE)
    public MaintenanceTicketResponse assign(
            @PathVariable Long id, @Valid @RequestBody AssignMaintenanceTicketRequest request) {
        return assignmentService.assign(id, request);
    }

    @PatchMapping("/{id}/status")
    @RequiresPermission(Permission.TICKET_STATUS)
    public MaintenanceTicketResponse advance(
            @PathVariable Long id, @Valid @RequestBody AdvanceMaintenanceTicketStatusRequest request) {
        return statusService.advance(id, request);
    }

    @GetMapping("/{id}/interventions")
    @RequiresPermission(Permission.INTERVENTION_VIEW)
    public List<MaintenanceInterventionResponse> listInterventions(@PathVariable Long id) {
        return interventionQueryService.list(id);
    }

    @PostMapping("/{id}/interventions")
    @RequiresPermission(Permission.INTERVENTION_MANAGE)
    public ResponseEntity<MaintenanceInterventionResponse> recordIntervention(
            @PathVariable Long id,
            @Valid @RequestBody RecordMaintenanceInterventionRequest request) {
        MaintenanceInterventionResponse created = interventionService.record(id, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{interventionId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping
    @RequiresPermission(Permission.TICKET_MANAGE)
    public ResponseEntity<MaintenanceTicketResponse> create(
            @Valid @RequestBody CreateMaintenanceTicketRequest request) {
        MaintenanceTicketResponse created = creationService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping(value = "/reports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(Permission.FIELD_REPORT)
    public ResponseEntity<MaintenanceTicketResponse> report(
            @Valid @ModelAttribute FieldProblemReportRequest request,
            @RequestPart(name = "photo", required = false) MultipartFile photo) {
        MaintenanceTicketResponse created = reportService.submit(
                request, photo == null || photo.isEmpty() ? null : photo);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/tickets/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}/photo")
    @RequiresPermission(Permission.TICKET_PHOTO)
    public ResponseEntity<byte[]> photo(@PathVariable Long id) {
        TicketPhotoContent photo = photoQueryService.getPhoto(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.content());
    }
}
