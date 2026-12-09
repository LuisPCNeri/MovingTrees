package pt.ua.MovingTree.services;

import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import pt.ua.MovingTree.dtos.FieldProblemReportRequest;
import pt.ua.MovingTree.dtos.MaintenanceTicketResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketEventType;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketType;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.TicketPhotoStorageException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerContext;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class FieldProblemReportService {
    private static final MaintenanceTicketSeverity DEFAULT_SEVERITY = MaintenanceTicketSeverity.MEDIUM;

    private final AppUserRepository userRepository;
    private final VehicleRepository vehicleRepository;
    private final MaintenanceTicketRepository ticketRepository;
    private final MaintenanceDeadlineService deadlineService;
    private final MaintenanceTicketHistoryService historyService;
    private final CallerGuard callerGuard;
    private final CallerContext callerContext;
    private final TicketPhotoPolicy photoPolicy;
    private final TicketPhotoStorage photoStorage;
    private final EntityManager entityManager;

    public FieldProblemReportService(
            AppUserRepository userRepository,
            VehicleRepository vehicleRepository,
            MaintenanceTicketRepository ticketRepository,
            MaintenanceDeadlineService deadlineService,
            MaintenanceTicketHistoryService historyService,
            CallerGuard callerGuard,
            CallerContext callerContext,
            TicketPhotoPolicy photoPolicy,
            TicketPhotoStorage photoStorage,
            EntityManager entityManager) {
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
        this.ticketRepository = ticketRepository;
        this.deadlineService = deadlineService;
        this.historyService = historyService;
        this.callerGuard = callerGuard;
        this.callerContext = callerContext;
        this.photoPolicy = photoPolicy;
        this.photoStorage = photoStorage;
        this.entityManager = entityManager;
    }

    public MaintenanceTicketResponse submit(FieldProblemReportRequest request, MultipartFile photo) {
        Long municipalityId = callerGuard.requireFieldWorker();
        Long reporterId = callerContext.userId();
        if (reporterId == null) {
            throw new ForbiddenOperationException("Field worker session has no user identity");
        }
        AppUser reporter = userRepository.findByMunicipality_IdAndId(municipalityId, reporterId)
                .filter(user -> user.getRole() == AppUserRole.FIELD_WORKER
                        && user.getStatus() == AppUserStatus.ACTIVE)
                .orElseThrow(() -> new ForbiddenOperationException("Only active field workers can report problems"));
        var vehicle = vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(
                        request.vehicleId(), municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(request.vehicleId()));

        StoredPhoto storedPhoto = storePhoto(photo);
        try {
            Instant deadline = deadlineService.deadlineFor(municipalityId, DEFAULT_SEVERITY);
            MaintenanceTicket ticket = new MaintenanceTicket(
                    vehicle,
                    MaintenanceTicketType.OTHER.code(),
                    DEFAULT_SEVERITY,
                    deadline,
                    MaintenanceTicketSource.FIELD_REPORT,
                    request.description().trim(),
                    reporter,
                    storedPhoto == null ? null : storedPhoto.key(),
                    storedPhoto == null ? null : storedPhoto.contentType());
            MaintenanceTicket saved = ticketRepository.saveAndFlush(ticket);
            entityManager.refresh(saved);
            historyService.record(
                    saved,
                    MaintenanceTicketEventType.CREATED,
                    reporter,
                    null,
                    MaintenanceTicketStatus.OPEN,
                    null,
                    null);
            return MaintenanceTicketResponse.from(saved);
        } catch (RuntimeException exception) {
            deletePhotoAfterFailure(storedPhoto, exception);
            throw exception;
        }
    }

    private StoredPhoto storePhoto(MultipartFile photo) {
        if (photo == null) {
            return null;
        }
        try {
            byte[] content = photo.getBytes();
            String contentType = photo.getContentType();
            photoPolicy.validate(content, contentType);
            return new StoredPhoto(photoStorage.store(content, contentType), contentType);
        } catch (IOException exception) {
            throw new TicketPhotoStorageException(exception);
        }
    }

    private void deletePhotoAfterFailure(StoredPhoto photo, RuntimeException originalException) {
        if (photo == null) {
            return;
        }
        try {
            photoStorage.delete(photo.key());
        } catch (IOException cleanupException) {
            originalException.addSuppressed(cleanupException);
        }
    }

    private record StoredPhoto(String key, String contentType) {
    }
}
