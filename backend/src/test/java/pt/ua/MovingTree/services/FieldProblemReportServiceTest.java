package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.FieldProblemReportRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.exceptions.TicketPhotoStorageException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerContext;
import pt.ua.MovingTree.security.CallerGuard;

@DisplayName("Field problem report service")
class FieldProblemReportServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final long REPORTER_ID = 31L;
    private static final long VEHICLE_ID = 41L;
    private static final Instant DEADLINE = Instant.parse("2030-01-02T10:00:00Z");
    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0x01
    };

    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final MaintenanceDeadlineService deadlineService = mock(MaintenanceDeadlineService.class);
    private final MaintenanceTicketHistoryService historyService = mock(MaintenanceTicketHistoryService.class);
    private final CallerGuard callerGuard = mock(CallerGuard.class);
    private final CallerContext callerContext = mock(CallerContext.class);
    private final TicketPhotoPolicy photoPolicy = new TicketPhotoPolicy();
    private final TicketPhotoStorage photoStorage = mock(TicketPhotoStorage.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private FieldProblemReportService service;
    private AppUser reporter;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        service = new FieldProblemReportService(
                userRepository,
                vehicleRepository,
                ticketRepository,
                deadlineService,
                historyService,
                callerGuard,
                callerContext,
                photoPolicy,
                photoStorage,
                entityManager);
        reporter = mock(AppUser.class);
        vehicle = mock(Vehicle.class);
        when(callerGuard.requireFieldWorker()).thenReturn(MUNICIPALITY_ID);
        when(callerContext.userId()).thenReturn(REPORTER_ID);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, REPORTER_ID))
                .thenReturn(Optional.of(reporter));
        when(reporter.getRole()).thenReturn(AppUserRole.FIELD_WORKER);
        when(reporter.getStatus()).thenReturn(AppUserStatus.ACTIVE);
        when(reporter.getId()).thenReturn(REPORTER_ID);
        when(reporter.getName()).thenReturn("Paulo Worker");
        when(vehicle.getId()).thenReturn(VEHICLE_ID);
        when(vehicle.getMunicipality()).thenReturn(mock(Municipality.class));
        when(vehicle.getUniqueSerial()).thenReturn("MT-001");
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(VEHICLE_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.of(vehicle));
        when(deadlineService.deadlineFor(MUNICIPALITY_ID, MaintenanceTicketSeverity.MEDIUM)).thenReturn(DEADLINE);
        when(ticketRepository.saveAndFlush(any(MaintenanceTicket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Rejects reporting a vehicle outside the worker's municipality")
    @Requirement("MT-47")
    void rejectsVehicleOutsideMunicipality() {
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(VEHICLE_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.empty());

        assertThrows(VehicleNotFoundException.class, () -> service.submit(request(), null));
        verifyNoInteractions(photoStorage);
    }

    @Test
    @DisplayName("Handles a photo storage failure without creating a report")
    void handlesPhotoStorageFailure() throws Exception {
        MultipartFile photo = pngUpload();
        when(photoStorage.store(PNG, "image/png")).thenThrow(new IOException("disk unavailable"));

        assertThrows(TicketPhotoStorageException.class, () -> service.submit(request(), photo));
        verifyNoInteractions(ticketRepository, historyService);
    }

    @Test
    @DisplayName("Creates a field report with the worker as reporter")
    void createsFieldReportWithReporter() {
        var response = service.submit(request(), null);

        assertEquals("other", response.type());
        assertEquals(MaintenanceTicketSeverity.MEDIUM.name(), response.severity());
        assertEquals(MaintenanceTicketSource.FIELD_REPORT.name(), response.source());
        assertEquals("The rear brake is loose", response.description());
        assertEquals(REPORTER_ID, response.reporterId());
        assertEquals("Paulo Worker", response.reporterName());
        verify(historyService).record(
                any(MaintenanceTicket.class),
                eq(MaintenanceTicketEventType.CREATED),
                eq(reporter),
                eq(null),
                eq(MaintenanceTicketStatus.OPEN),
                eq(null),
                eq(null));
    }

    private FieldProblemReportRequest request() {
        return new FieldProblemReportRequest(VEHICLE_ID, "The rear brake is loose");
    }

    private MultipartFile pngUpload() {
        return new MockMultipartFile("photo", "brake.png", "image/png", PNG);
    }
}
