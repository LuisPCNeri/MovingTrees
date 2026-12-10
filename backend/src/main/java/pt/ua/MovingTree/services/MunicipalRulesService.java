package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.MunicipalRulesResponse;
import pt.ua.MovingTree.dtos.RestrictedVehicleTypesRequest;
import pt.ua.MovingTree.dtos.UpdateMunicipalRulesRequest;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.exceptions.InvalidMunicipalRulesException;
import pt.ua.MovingTree.exceptions.MunicipalityNotFoundException;
import pt.ua.MovingTree.repositories.MunicipalRuleTeamVehicleTypeRepository;
import pt.ua.MovingTree.repositories.MunicipalRuleTeamVehicleTypeRepository.TeamRestriction;
import pt.ua.MovingTree.repositories.MunicipalRuleVersionRepository;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.TeamRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class MunicipalRulesService {
    private static final Instant INITIAL_EFFECTIVE_AT = Instant.EPOCH;

    private final MunicipalRuleVersionRepository versionRepository;
    private final MunicipalRuleTeamVehicleTypeRepository restrictionRepository;
    private final MunicipalityRepository municipalityRepository;
    private final TeamRepository teamRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final HubRepository hubRepository;
    private final HubOccupancyMonitor occupancyMonitor;
    private final CallerGuard callerGuard;
    private final Clock clock;

    public MunicipalRulesService(
            MunicipalRuleVersionRepository versionRepository,
            MunicipalRuleTeamVehicleTypeRepository restrictionRepository,
            MunicipalityRepository municipalityRepository,
            TeamRepository teamRepository,
            VehicleTypeRepository vehicleTypeRepository,
            HubRepository hubRepository,
            HubOccupancyMonitor occupancyMonitor,
            CallerGuard callerGuard,
            Clock clock) {
        this.versionRepository = versionRepository;
        this.restrictionRepository = restrictionRepository;
        this.municipalityRepository = municipalityRepository;
        this.teamRepository = teamRepository;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.hubRepository = hubRepository;
        this.occupancyMonitor = occupancyMonitor;
        this.callerGuard = callerGuard;
        this.clock = clock;
    }

    public MunicipalRulesResponse currentMine() {
        long municipalityId = callerGuard.requireMunicipalAdministrator();
        return response(current(municipalityId, clock.instant()));
    }

    public List<MunicipalRulesResponse> historyMine() {
        long municipalityId = callerGuard.requireMunicipalAdministrator();
        current(municipalityId, clock.instant());
        return versionRepository.findAllByMunicipality_IdOrderByVersionNumberDesc(municipalityId)
                .stream().map(this::response).toList();
    }

    public MunicipalRulesResponse createVersionMine(UpdateMunicipalRulesRequest request) {
        long municipalityId = callerGuard.requireMunicipalAdministrator();
        validateRanges(request);
        validateRestrictions(municipalityId, request.restrictedVehicleTypes());
        Municipality municipality = municipalityRepository.findByIdForUpdate(municipalityId)
                .orElseThrow(() -> new MunicipalityNotFoundException(municipalityId));

        Instant effectiveAt = clock.instant();
        List<MunicipalRuleVersion> activeVersions =
                versionRepository.findEffective(municipalityId, effectiveAt,
                        org.springframework.data.domain.PageRequest.of(0, 1));
        if (activeVersions.isEmpty()) {
            current(municipalityId, effectiveAt);
        }
        int nextVersion = versionRepository.lastVersionNumber(municipalityId) + 1;
        MunicipalRuleVersion version = versionRepository.saveAndFlush(new MunicipalRuleVersion(
                municipality,
                nextVersion,
                effectiveAt,
                request.maxTripDurationMinutes(),
                request.minimumBatteryPercent(),
                request.pickupWindowMinutes(),
                request.hubMinimumOccupancy(),
                request.hubMaximumOccupancy(),
                request.depositAmount(),
                request.overtimeRatePerMinute(),
                request.availabilityTargetPercent()));
        List<TeamRestriction> restrictions = toRestrictions(request.restrictedVehicleTypes());
        restrictionRepository.replaceForVersion(version.getId(), municipalityId, restrictions);
        restrictionRepository.replaceLegacyCurrent(municipalityId, restrictions);
        hubRepository.findAllByMunicipality_Id(municipalityId).forEach(hub -> {
            hub.updateOccupancyLimits(request.hubMinimumOccupancy(), request.hubMaximumOccupancy());
            occupancyMonitor.recalculate(hub);
        });
        municipality.updateMunicipalRuleValues(
                request.maxTripDurationMinutes(),
                request.minimumBatteryPercent(),
                request.pickupWindowMinutes(),
                request.depositAmount(),
                request.overtimeRatePerMinute());
        municipalityRepository.save(municipality);
        return MunicipalRulesResponse.from(version, restrictions);
    }

    public MunicipalRulesResponse updatePaymentConfigurationMine(
            java.math.BigDecimal depositAmount, java.math.BigDecimal overtimeRatePerMinute) {
        long municipalityId = callerGuard.requireMunicipalAdministrator();
        MunicipalRuleVersion current = current(municipalityId, clock.instant());
        UpdateMunicipalRulesRequest update = new UpdateMunicipalRulesRequest(
                current.getMaxTripDurationMinutes(),
                current.getMinimumBatteryPercent(),
                current.getPickupWindowMinutes(),
                current.getHubMinimumOccupancy(),
                current.getHubMaximumOccupancy(),
                depositAmount,
                overtimeRatePerMinute,
                current.getAvailabilityTargetPercent(),
                restrictions(current).stream()
                        .map(rule -> new pt.ua.MovingTree.dtos.RestrictedVehicleTypesRequest(
                                rule.teamId(), rule.vehicleTypeIds()))
                        .toList());
        return createVersionMine(update);
    }

    public MunicipalRuleVersion current(Long municipalityId, Instant at) {
        return versionRepository.findEffectiveAt(municipalityId, at)
                .orElseGet(() -> createInitialVersion(municipalityId, at));
    }

    public List<TeamRestriction> restrictions(MunicipalRuleVersion version) {
        return restrictionRepository.findAllForVersion(version.getId());
    }

    public MunicipalRuleVersion currentNow(Long municipalityId) {
        return current(municipalityId, clock.instant());
    }

    private MunicipalRuleVersion createInitialVersion(Long municipalityId, Instant at) {
        Municipality municipality = municipalityRepository.findByIdForUpdate(municipalityId)
                .orElseThrow(() -> new MunicipalityNotFoundException(municipalityId));
        var existing = versionRepository.findEffectiveAt(municipalityId, at);
        if (existing.isPresent()) {
            return existing.get();
        }
        MunicipalRuleVersion version = versionRepository.saveAndFlush(new MunicipalRuleVersion(
                municipality, 1, INITIAL_EFFECTIVE_AT,
                municipality.getMaxReservationDurationMinutes(),
                municipality.getMinReservationBatteryPercent(),
                municipality.getReservationPickupWindowMinutes(),
                null, null,
                municipality.getDepositAmount(), municipality.getOvertimeRatePerMinute(), 90));
        restrictionRepository.replaceForVersion(
                version.getId(), municipalityId, restrictionRepository.findLegacyRestrictions(municipalityId));
        return version;
    }

    private MunicipalRulesResponse response(MunicipalRuleVersion version) {
        return MunicipalRulesResponse.from(version, restrictions(version));
    }

    private void validateRanges(UpdateMunicipalRulesRequest request) {
        if (request.hubMinimumOccupancy() != null
                && request.hubMaximumOccupancy() != null
                && request.hubMinimumOccupancy() > request.hubMaximumOccupancy()) {
            throw new InvalidMunicipalRulesException("Hub minimum occupancy must not exceed the maximum");
        }
    }

    private void validateRestrictions(Long municipalityId, List<RestrictedVehicleTypesRequest> submitted) {
        Set<Long> seenTeams = new HashSet<>();
        for (RestrictedVehicleTypesRequest restriction : submitted) {
            if (!seenTeams.add(restriction.teamId())) {
                throw new InvalidMunicipalRulesException("Each team may appear only once in restrictedVehicleTypes");
            }
            if (teamRepository.findByMunicipality_IdAndId(municipalityId, restriction.teamId()).isEmpty()) {
                throw new InvalidMunicipalRulesException("Team must belong to the caller's municipality");
            }
            Set<Long> seenTypes = new HashSet<>();
            for (Long vehicleTypeId : restriction.vehicleTypeIds()) {
                if (!seenTypes.add(vehicleTypeId)) {
                    throw new InvalidMunicipalRulesException("Vehicle type IDs must not be repeated");
                }
                if (vehicleTypeRepository.findByIdAndMunicipality_Id(vehicleTypeId, municipalityId).isEmpty()) {
                    throw new InvalidMunicipalRulesException("Vehicle types must belong to the caller's municipality");
                }
            }
        }
    }

    private List<TeamRestriction> toRestrictions(List<RestrictedVehicleTypesRequest> requests) {
        List<TeamRestriction> result = new ArrayList<>();
        for (RestrictedVehicleTypesRequest request : requests) {
            result.add(new TeamRestriction(request.teamId(), List.copyOf(request.vehicleTypeIds())));
        }
        return List.copyOf(result);
    }
}
