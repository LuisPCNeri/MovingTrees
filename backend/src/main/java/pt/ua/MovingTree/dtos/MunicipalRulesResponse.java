package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.repositories.MunicipalRuleTeamVehicleTypeRepository.TeamRestriction;

public record MunicipalRulesResponse(
        Long id,
        int version,
        Instant effectiveAt,
        int maxTripDurationMinutes,
        int minimumBatteryPercent,
        int pickupWindowMinutes,
        Integer hubMinimumOccupancy,
        Integer hubMaximumOccupancy,
        BigDecimal depositAmount,
        BigDecimal overtimeRatePerMinute,
        int availabilityTargetPercent,
        List<RestrictedVehicleTypes> restrictedVehicleTypes) {

    public static MunicipalRulesResponse from(
            MunicipalRuleVersion version, List<TeamRestriction> restrictions) {
        return new MunicipalRulesResponse(
                version.getId(),
                version.getVersionNumber(),
                version.getEffectiveAt(),
                version.getMaxTripDurationMinutes(),
                version.getMinimumBatteryPercent(),
                version.getPickupWindowMinutes(),
                version.getHubMinimumOccupancy(),
                version.getHubMaximumOccupancy(),
                version.getDepositAmount(),
                version.getOvertimeRatePerMinute(),
                version.getAvailabilityTargetPercent(),
                restrictions.stream()
                        .map(rule -> new RestrictedVehicleTypes(rule.teamId(), rule.vehicleTypeIds()))
                        .toList());
    }

    public record RestrictedVehicleTypes(Long teamId, List<Long> vehicleTypeIds) {
    }
}
