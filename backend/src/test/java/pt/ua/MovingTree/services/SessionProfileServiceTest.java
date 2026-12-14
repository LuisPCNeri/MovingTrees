package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.UnauthenticatedException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.security.CallerContext;

class SessionProfileServiceTest {
    private static final long USER_ID = 17L;
    private static final long MUNICIPALITY_ID = 23L;
    private static final long TEAM_ID = 41L;

    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final CallerContext callerContext = mock(CallerContext.class);
    private SessionProfileService service;

    @BeforeEach
    void setUp() {
        service = new SessionProfileService(userRepository, callerContext);
    }

    @Test
    @Requirement("MT-30")
    void mapsSessionRoleAndOrganizationIdsToProfileAndPermissions() {
        when(callerContext.userId()).thenReturn(USER_ID);
        when(callerContext.municipalityId()).thenReturn(MUNICIPALITY_ID);
        when(callerContext.teamId()).thenReturn(TEAM_ID);
        when(callerContext.role()).thenReturn(AppUserRole.FIELD_WORKER);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(Optional.of(activeWorker()));

        var profile = service.currentProfile();

        assertEquals(USER_ID, profile.id());
        assertEquals("Paulo Worker", profile.name());
        assertEquals(AppUserRole.FIELD_WORKER, profile.role());
        assertEquals(AppUserStatus.ACTIVE, profile.status());
        assertEquals(MUNICIPALITY_ID, profile.municipalityId());
        assertEquals(TEAM_ID, profile.teamId());
        assertEquals(List.of(
                "VEHICLE_AVAILABILITY",
                "RESERVATION_CREATE",
                "RESERVATION_READ_OWN",
                "VEHICLE_RECOMMENDATIONS"), profile.permissions());
    }

    @Test
    void missingSessionIdentityIsUnauthorized() {
        when(callerContext.userId()).thenReturn(null);

        assertThrows(UnauthenticatedException.class, service::currentProfile);
        verifyNoInteractions(userRepository);
    }

    @Test
    void roleWithoutImplementedGuardedOperationsGetsNoPermissions() {
        when(callerContext.userId()).thenReturn(USER_ID);
        when(callerContext.municipalityId()).thenReturn(MUNICIPALITY_ID);
        when(callerContext.teamId()).thenReturn(TEAM_ID);
        when(callerContext.role()).thenReturn(AppUserRole.FIELD_TECHNICIAN);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(Optional.of(activeWorker()));

        assertEquals(List.of(), service.currentProfile().permissions());
    }

    private AppUser activeWorker() {
        Municipality municipality = new Municipality("Session Profile Municipality");
        Team team = new Team(municipality, "Parks");
        AppUser user = new AppUser(
                municipality,
                team,
                "Paulo Worker",
                "paulo@example.test",
                "unused-password-hash",
                AppUserRole.FIELD_WORKER);
        user.changeStatus(AppUserStatus.ACTIVE);
        return user;
    }
}
