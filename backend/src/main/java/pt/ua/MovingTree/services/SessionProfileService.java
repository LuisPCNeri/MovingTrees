package pt.ua.MovingTree.services;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.SessionProfileResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.exceptions.UnauthenticatedException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.security.CallerContext;

@Service
@Transactional(readOnly = true)
public class SessionProfileService {
    private final AppUserRepository userRepository;
    private final CallerContext callerContext;

    public SessionProfileService(AppUserRepository userRepository, CallerContext callerContext) {
        this.userRepository = userRepository;
        this.callerContext = callerContext;
    }

    public SessionProfileResponse currentProfile() {
        Long userId = callerContext.userId();
        Long municipalityId = callerContext.municipalityId();
        Long teamId = callerContext.teamId();
        AppUserRole role = callerContext.role();
        if (userId == null || municipalityId == null || teamId == null || role == null) {
            throw new UnauthenticatedException();
        }

        AppUser user = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .orElseThrow(UnauthenticatedException::new);

        return new SessionProfileResponse(
                userId,
                user.getName(),
                user.getUsername(),
                role,
                user.getStatus(),
                municipalityId,
                teamId,
                permissionsFor(role));
    }

    private List<String> permissionsFor(AppUserRole role) {
        return switch (role) {
            case MUNICIPAL_ADMINISTRATOR -> List.of("USER_MANAGEMENT", "TEAM_READ");
            case FLEET_OPERATOR -> List.of(
                    "FLEET_MANAGEMENT",
                    "HUB_MANAGEMENT",
                    "OCCUPANCY_ALERTS",
                    "RESERVATION_READ");
            case FIELD_WORKER -> List.of(
                    "VEHICLE_AVAILABILITY",
                    "RESERVATION_CREATE",
                    "RESERVATION_READ_OWN",
                    "VEHICLE_RECOMMENDATIONS");
            case FIELD_TECHNICIAN, CLIENT_MANAGER, PLATFORM_ADMIN -> List.of();
        };
    }
}
