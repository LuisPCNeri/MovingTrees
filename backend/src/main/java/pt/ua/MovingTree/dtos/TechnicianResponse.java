package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.AppUser;

public record TechnicianResponse(Long id, String name, String username, Long teamId) {
    public static TechnicianResponse from(AppUser user) {
        return new TechnicianResponse(user.getId(), user.getName(), user.getUsername(), user.getTeam().getId());
    }
}
