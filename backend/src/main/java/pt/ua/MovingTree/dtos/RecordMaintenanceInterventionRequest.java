package pt.ua.MovingTree.dtos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pt.ua.MovingTree.enums.MaintenanceInterventionType;

public record RecordMaintenanceInterventionRequest(
        @NotNull MaintenanceInterventionType type,
        @Size(max = 2000) String notes) {

    @JsonIgnore
    @AssertTrue(message = "notes are required for a repair intervention")
    public boolean isRepairNotesPresent() {
        return type != MaintenanceInterventionType.REPAIR
                || (notes != null && !notes.isBlank());
    }
}
