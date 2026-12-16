package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.TicketPhotoNotFoundException;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.security.CallerContext;

@DisplayName("Maintenance ticket photo query")
class MaintenanceTicketPhotoQueryServiceTest {
    private static final long MUNICIPALITY_ID = 17L;
    private static final long OPERATOR_ID = 31L;
    private static final long TICKET_ID = 41L;

    private final MaintenanceTicketRepository ticketRepository = mock(MaintenanceTicketRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final CallerContext callerContext = mock(CallerContext.class);
    private final TicketPhotoStorage photoStorage = mock(TicketPhotoStorage.class);

    private MaintenanceTicketPhotoQueryService service;
    private MaintenanceTicket ticket;

    @BeforeEach
    void setUp() {
        service = new MaintenanceTicketPhotoQueryService(
                ticketRepository, userRepository, callerContext, photoStorage);
        AppUser operator = mock(AppUser.class);
        ticket = mock(MaintenanceTicket.class);
        when(callerContext.role()).thenReturn(AppUserRole.FLEET_OPERATOR);
        when(callerContext.municipalityId()).thenReturn(MUNICIPALITY_ID);
        when(callerContext.userId()).thenReturn(OPERATOR_ID);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, OPERATOR_ID))
                .thenReturn(Optional.of(operator));
        when(operator.getRole()).thenReturn(AppUserRole.FLEET_OPERATOR);
        when(operator.getStatus()).thenReturn(AppUserStatus.ACTIVE);
        when(ticketRepository.findByIdAndMunicipality_Id(TICKET_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.of(ticket));
    }

    @Test
    @DisplayName("Returns a ticket photo with its stored content type")
    void returnsPhotoContentType() throws Exception {
        byte[] content = {(byte) 0x89, 'P', 'N', 'G'};
        String key = "3e4f7a30-9456-46fb-9d50-3a872f6f6673";
        when(ticket.getPhotoKey()).thenReturn(key);
        when(ticket.getPhotoContentType()).thenReturn("image/png");
        when(photoStorage.read(key)).thenReturn(Optional.of(content));

        var photo = service.getPhoto(TICKET_ID);

        assertEquals("image/png", photo.contentType());
        assertArrayEquals(content, photo.content());
    }

    @Test
    @DisplayName("Treats a ticket without a photo as not found")
    @Requirement("MT-47")
    void treatsMissingPhotoAsNotFound() {
        when(ticket.getPhotoKey()).thenReturn(null);

        assertThrows(TicketPhotoNotFoundException.class, () -> service.getPhoto(TICKET_ID));
        verifyNoInteractions(photoStorage);
    }

    @Test
    @DisplayName("Prevents a technician who is not assigned to the ticket from viewing the photo")
    void preventsUnassignedTechnicianPhotoAccess() throws Exception {
        AppUser technician = mock(AppUser.class);
        when(callerContext.role()).thenReturn(AppUserRole.FIELD_TECHNICIAN);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, OPERATOR_ID))
                .thenReturn(Optional.of(technician));
        when(technician.getRole()).thenReturn(AppUserRole.FIELD_TECHNICIAN);
        when(technician.getStatus()).thenReturn(AppUserStatus.ACTIVE);
        when(ticket.getAssignee()).thenReturn(null);

        assertThrows(ForbiddenOperationException.class, () -> service.getPhoto(TICKET_ID));
        verify(photoStorage, never()).read(org.mockito.ArgumentMatchers.anyString());
    }
}
