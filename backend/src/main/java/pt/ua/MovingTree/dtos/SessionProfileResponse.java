package pt.ua.MovingTree.dtos;

import java.util.List;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;

public record SessionProfileResponse(
        Long id,
        String name,
        String username,
        AppUserRole role,
        AppUserStatus status,
        Long municipalityId,
        Long teamId,
        List<String> permissions) {
    public SessionProfileResponse {
        permissions = List.copyOf(permissions);
    }
}
