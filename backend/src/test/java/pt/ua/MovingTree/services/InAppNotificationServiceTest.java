package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.domain.FaultHandler;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Notification;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.NotificationRepository;

@DisplayName("In-app notification service")
class InAppNotificationServiceTest {
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final NotificationRepository notificationRepository = mock(NotificationRepository.class);
    private final InAppNotificationService service =
            new InAppNotificationService(userRepository, notificationRepository);

    private static final long MUNICIPALITY_ID = 42L;

    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        Municipality municipality = new Municipality("Lisbon");
        ReflectionTestUtils.setField(municipality, "id", MUNICIPALITY_ID);
        VehicleType type = new VehicleType("Cargo bike", 500, 100, 60, municipality);
        Hub hub = new Hub(municipality, "Central Hub", 38.7, -9.1);
        vehicle = new Vehicle("MT-1", type, hub, VehicleStatus.AVAILABLE, municipality);
    }

    @Test
    @DisplayName("Creates one unread notification for every active fleet operator in the municipality")
    @Requirement("MT-45")
    void createsUnreadNotificationForEveryActiveOperator() {
        AppUser first = mock(AppUser.class);
        AppUser second = mock(AppUser.class);
        when(userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                MUNICIPALITY_ID, AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE))
                .thenReturn(List.of(first, second));

        service.notifyOperators(vehicle, FaultHandler.FAULT_NOTIFICATION_TYPE, "MT-1");

        ArgumentCaptor<Notification> notifications = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(2)).save(notifications.capture());
        assertEquals(List.of(first, second),
                notifications.getAllValues().stream().map(Notification::getRecipient).toList());
        notifications.getAllValues().forEach(notification -> {
            assertEquals(FaultHandler.FAULT_NOTIFICATION_TYPE, notification.getType());
            assertEquals("MT-1", notification.getReference());
            assertFalse(notification.isRead());
        });
    }

    @Test
    @DisplayName("Does not create a notification when the municipality has no active fleet operator")
    @Requirement("MT-45")
    void doesNotCreateNotificationWithoutOperators() {
        when(userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                MUNICIPALITY_ID, AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE))
                .thenReturn(List.of());

        service.notifyOperators(vehicle, FaultHandler.FAULT_NOTIFICATION_TYPE, "MT-1");

        verify(notificationRepository, never()).save(any(Notification.class));
    }
}
