package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FieldProblemReportRequest(
        @NotNull Long vehicleId,
        @NotBlank @Size(max = 2000) String description) {
}
