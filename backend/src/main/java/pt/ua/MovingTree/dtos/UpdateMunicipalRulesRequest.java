package pt.ua.MovingTree.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

public record UpdateMunicipalRulesRequest(
        @NotNull @Positive Integer maxTripDurationMinutes,
        @NotNull @Min(0) @Max(100) Integer minimumBatteryPercent,
        @NotNull @Positive Integer pickupWindowMinutes,
        @Min(0) Integer hubMinimumOccupancy,
        @Min(0) Integer hubMaximumOccupancy,
        @NotNull @DecimalMin("0.00") BigDecimal depositAmount,
        @NotNull @DecimalMin("0.00") BigDecimal overtimeRatePerMinute,
        @NotNull @Min(0) @Max(100) Integer availabilityTargetPercent,
        @NotNull List<@NotNull @Valid RestrictedVehicleTypesRequest> restrictedVehicleTypes) {
}
