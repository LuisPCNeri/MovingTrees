package pt.ua.MovingTree.services;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.Recommendation;
import pt.ua.MovingTree.domain.RecommendationCriteria;
import pt.ua.MovingTree.domain.UnmetRequirement;
import pt.ua.MovingTree.domain.VehicleCandidate;
import pt.ua.MovingTree.domain.VehicleRecommendationEngine;
import pt.ua.MovingTree.dtos.CreateRecommendationRequest;
import pt.ua.MovingTree.dtos.RecommendationResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.BookableVehicleFilter;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class RecommendationService {
    private final CallerGuard callerGuard;
    private final AppUserRepository userRepository;
    private final HubRepository hubRepository;
    private final VehicleRepository vehicleRepository;
    private final TeamVehicleTypeRestrictionRepository restrictionRepository;
    private final VehicleRecommendationEngine recommendationEngine;

    public RecommendationService(
            CallerGuard callerGuard,
            AppUserRepository userRepository,
            HubRepository hubRepository,
            VehicleRepository vehicleRepository,
            TeamVehicleTypeRestrictionRepository restrictionRepository,
            VehicleRecommendationEngine recommendationEngine) {
        this.callerGuard = callerGuard;
        this.userRepository = userRepository;
        this.hubRepository = hubRepository;
        this.vehicleRepository = vehicleRepository;
        this.restrictionRepository = restrictionRepository;
        this.recommendationEngine = recommendationEngine;
    }

    public RecommendationResponse recommend(CreateRecommendationRequest request) {
        Long municipalityId = callerGuard.requireFieldWorkerAccess();
        Long userId = callerGuard.requireCallerUserId();
        AppUser user = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("Caller is not a municipality user"));
        if (user.getRole() != AppUserRole.FIELD_WORKER || user.getStatus() != AppUserStatus.ACTIVE) {
            throw new ForbiddenOperationException("Only active field workers can request recommendations");
        }

        Hub hub = hubRepository.findByIdAndMunicipality_Id(request.hubId(), municipalityId)
                .orElseThrow(() -> new HubNotFoundException(request.hubId()));

        int minBatteryPercent = hub.getMunicipality().getMinReservationBatteryPercent();
        Set<Long> restrictedTypeIds = restrictionRepository
                .findRestrictedVehicleTypeIds(municipalityId, user.getTeam().getId());
        List<Vehicle> vehicles = vehicleRepository.findBookable(new BookableVehicleFilter(
                municipalityId, request.hubId(), null, null, null, (double) minBatteryPercent));

        List<VehicleCandidate> candidates = vehicles.stream()
                .map(vehicle -> toCandidate(vehicle, restrictedTypeIds))
                .toList();
        Recommendation recommendation = recommendationEngine.recommend(
                new RecommendationCriteria(request.loadKg(), request.distanceKm()),
                minBatteryPercent,
                candidates);

        Map<Long, Vehicle> vehiclesById = vehicles.stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity()));
        List<RecommendationResponse.Suggestion> suggestions = recommendation.vehicles().stream()
                .map(candidate -> toSuggestion(candidate, vehiclesById.get(candidate.id())))
                .toList();

        return new RecommendationResponse(
                hub.getId(),
                request.loadKg(),
                request.distanceKm(),
                suggestions,
                recommendation.unmetRequirements().stream().map(RecommendationService::unmetKey).toList(),
                recommendation.noMatchMessage());
    }

    private VehicleCandidate toCandidate(Vehicle vehicle, Set<Long> restrictedTypeIds) {
        return new VehicleCandidate(
                vehicle.getId(),
                vehicle.getUniqueSerial(),
                vehicle.getVehicleType().getMaxLoad(),
                vehicle.getVehicleType().getAutonomy(),
                vehicle.getBatteryPercent(),
                vehicle.isActive(),
                vehicle.isDeleted(),
                vehicle.isPendingMaintenance(),
                restrictedTypeIds.contains(vehicle.getVehicleType().getId()),
                vehicle.getStatus());
    }

    private RecommendationResponse.Suggestion toSuggestion(VehicleCandidate candidate, Vehicle vehicle) {
        return new RecommendationResponse.Suggestion(
                candidate.id(),
                candidate.uniqueSerial(),
                vehicle.getVehicleType().getName(),
                candidate.batteryPercent(),
                candidate.maxLoadKg(),
                candidate.autonomyKm());
    }

    private static String unmetKey(UnmetRequirement requirement) {
        return switch (requirement) {
            case LOAD -> "loadKg";
            case DISTANCE -> "distanceKm";
        };
    }
}
