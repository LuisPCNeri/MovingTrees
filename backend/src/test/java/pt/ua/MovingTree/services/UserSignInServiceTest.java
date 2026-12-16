package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.InvalidCredentialsException;
import pt.ua.MovingTree.repositories.AppUserRepository;

@ExtendWith(MockitoExtension.class)
class UserSignInServiceTest {
    private static final String USERNAME = "worker@example.test";
    private static final String PASSWORD = "correct-password";

    @Mock
    private AppUserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private UserSignInService service;

    @BeforeEach
    void setUp() {
        service = new UserSignInService(userRepository, passwordEncoder);
    }

    @Test
    @Requirement("MT-30")
    void acceptsPasswordMatchingStoredHash() {
        AppUser user = activeUser(USERNAME);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));

        var response = service.signIn(USERNAME, PASSWORD);

        assertEquals(USERNAME, response.username());
        assertEquals(AppUserRole.FIELD_WORKER, response.role());
        assertEquals(AppUserStatus.ACTIVE, response.status());
    }

    @Test
    @Requirement("MT-30")
    void wrongPasswordUnknownUsernameAndInactiveAccountShareGenericFailure() {
        when(userRepository.findByUsername("wrong-password"))
                .thenReturn(Optional.of(activeUser("wrong-password")));
        when(userRepository.findByUsername("inactive-user"))
                .thenReturn(Optional.of(inactiveUser("inactive-user")));
        when(userRepository.findByUsername("unknown-user")).thenReturn(Optional.empty());

        InvalidCredentialsException wrongPassword = assertThrows(
                InvalidCredentialsException.class,
                () -> service.signIn("wrong-password", "incorrect-password"));
        InvalidCredentialsException unknownUsername = assertThrows(
                InvalidCredentialsException.class,
                () -> service.signIn("unknown-user", PASSWORD));
        InvalidCredentialsException inactiveAccount = assertThrows(
                InvalidCredentialsException.class,
                () -> service.signIn("inactive-user", PASSWORD));

        assertEquals("Invalid credentials", wrongPassword.getMessage());
        assertEquals(wrongPassword.getMessage(), unknownUsername.getMessage());
        assertEquals(wrongPassword.getMessage(), inactiveAccount.getMessage());
    }

    private AppUser activeUser(String username) {
        AppUser user = user(username);
        user.changeStatus(AppUserStatus.ACTIVE);
        return user;
    }

    private AppUser inactiveUser(String username) {
        return user(username);
    }

    private AppUser user(String username) {
        Municipality municipality = new Municipality("Test Municipality");
        Team team = new Team(municipality, "Parks");
        return new AppUser(
                municipality,
                team,
                "Test Worker",
                username,
                passwordEncoder.encode(PASSWORD),
                AppUserRole.FIELD_WORKER);
    }
}
