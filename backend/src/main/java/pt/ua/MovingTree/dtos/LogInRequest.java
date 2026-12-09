package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LogInRequest (
    @NotBlank @Size(max = 255) String username,
    @NotBlank @Size(max = 72)  String password
) {}
