package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.VehicleStatus;

@DisplayName("Vehicle recommendation engine")
class VehicleRecommendationEngineTest {
    private static final double MIN_BATTERY = 25.0;
    private static final RecommendationCriteria TASK = new RecommendationCriteria(50, 12);

    private final VehicleRecommendationEngine engine = new VehicleRecommendationEngine();

    @Test
    @DisplayName("Recommends only suitable vehicles in ranked order and shows load and autonomy")
    @Requirement("MT-36")
    void recommendsSuitableVehiclesInRankedOrder() {
        VehicleCandidate tooSmall = candidate(1L, "EB-15", 15, 40, 90.0);
        VehicleCandidate cargoBike = candidate(2L, "CB-60", 60, 48, 80.0);
        VehicleCandidate tricycle = candidate(3L, "TR-80", 80, 35, 95.0);
        VehicleCandidate tooShortRange = candidate(4L, "CB-LOW", 60, 10, 99.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(tooSmall, cargoBike, tricycle, tooShortRange));

        assertTrue(recommendation.hasVehicles());
        assertEquals(List.of("CB-60", "TR-80"), serials(recommendation));
        assertEquals(List.of(60, 80), recommendation.vehicles().stream().map(VehicleCandidate::maxLoadKg).toList());
        assertEquals(List.of(48, 35), recommendation.vehicles().stream().map(VehicleCandidate::autonomyKm).toList());
        assertTrue(recommendation.unmetRequirements().isEmpty());
        assertNull(recommendation.noMatchMessage());
    }

    @Test
    @DisplayName("Orders suitable vehicles by the tightest load capacity first")
    @Requirement("MT-36")
    void ordersByTightestLoadCapacity() {
        VehicleCandidate spacious = candidate(1L, "TR-80", 80, 40, 90.0);
        VehicleCandidate exact = candidate(2L, "CB-50", 50, 40, 70.0);
        VehicleCandidate roomy = candidate(3L, "CB-60", 60, 40, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(spacious, roomy, exact));

        assertEquals(List.of("CB-50", "CB-60", "TR-80"), serials(recommendation));
    }

    @Test
    @DisplayName("Breaks a load-capacity tie by the tightest autonomy")
    @Requirement("MT-36")
    void breaksLoadCapacityTiesByTightestAutonomy() {
        VehicleCandidate longRange = candidate(1L, "CB-LONG", 60, 48, 90.0);
        VehicleCandidate exactRange = candidate(2L, "CB-EXACT", 60, 12, 70.0);
        VehicleCandidate shortRange = candidate(3L, "CB-SHORT", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(longRange, shortRange, exactRange));

        assertEquals(List.of("CB-EXACT", "CB-SHORT", "CB-LONG"), serials(recommendation));
    }

    @Test
    @DisplayName("Breaks a load and autonomy tie by the higher battery level")
    @Requirement("MT-36")
    void breaksRemainingTiesByHigherBattery() {
        VehicleCandidate medium = candidate(1L, "CB-MEDIUM", 60, 20, 70.0);
        VehicleCandidate healthiest = candidate(2L, "CB-HEALTHY", 60, 20, 95.0);
        VehicleCandidate low = candidate(3L, "CB-LOW", 60, 20, 40.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(medium, low, healthiest));

        assertEquals(List.of("CB-HEALTHY", "CB-MEDIUM", "CB-LOW"), serials(recommendation));
    }

    @Test
    @DisplayName("Breaks a full tie deterministically by unique serial")
    @Requirement("MT-36")
    void breaksFullTiesByUniqueSerial() {
        VehicleCandidate second = candidate(1L, "CB-02", 60, 20, 80.0);
        VehicleCandidate first = candidate(2L, "CB-01", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(second, first));

        assertEquals(List.of("CB-01", "CB-02"), serials(recommendation));
    }

    @Test
    @DisplayName("Includes a vehicle whose load capacity equals the required load")
    @Requirement("MT-36")
    void includesLoadCapacityEqualToRequiredLoad() {
        VehicleCandidate exact = candidate(1L, "CB-50", 50, 20, 80.0);
        VehicleCandidate justBelow = candidate(2L, "CB-49", 49, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(exact, justBelow));

        assertEquals(List.of("CB-50"), serials(recommendation));
    }

    @Test
    @DisplayName("Includes a vehicle whose autonomy equals the required distance")
    @Requirement("MT-36")
    void includesAutonomyEqualToRequiredDistance() {
        VehicleCandidate exact = candidate(1L, "CB-12", 60, 12, 80.0);
        VehicleCandidate justBelow = candidate(2L, "CB-11", 60, 11, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(exact, justBelow));

        assertEquals(List.of("CB-12"), serials(recommendation));
    }

    @Test
    @DisplayName("Excludes vehicle types restricted for the worker's team")
    @Requirement("MT-36")
    void excludesRestrictedVehicleTypes() {
        VehicleCandidate restricted = candidate(
                1L, "TR-RESTRICTED", 80, 40, 95.0, true, false, false, true, VehicleStatus.AVAILABLE);
        VehicleCandidate allowed = candidate(2L, "CB-60", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(restricted, allowed));

        assertEquals(List.of("CB-60"), serials(recommendation));
    }

    @Test
    @DisplayName("Excludes a restricted type even when it is the only suitable vehicle")
    @Requirement("MT-36")
    void excludesRestrictedTypeWhenNothingElseFits() {
        VehicleCandidate restricted = candidate(
                1L, "TR-RESTRICTED", 80, 40, 95.0, true, false, false, true, VehicleStatus.AVAILABLE);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(restricted));

        assertFalse(recommendation.hasVehicles());
        assertEquals(List.of(UnmetRequirement.LOAD, UnmetRequirement.DISTANCE),
                recommendation.unmetRequirements());
    }

    @Test
    @DisplayName("Excludes vehicles below the municipal minimum battery and keeps the exact threshold")
    @Requirement("MT-36")
    void excludesVehiclesBelowMinimumBattery() {
        VehicleCandidate below = candidate(1L, "CB-BELOW", 60, 20, 24.9);
        VehicleCandidate exactlyAtMinimum = candidate(2L, "CB-AT-MIN", 60, 20, 25.0);
        VehicleCandidate healthy = candidate(3L, "CB-HEALTHY", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(below, exactlyAtMinimum, healthy));

        assertEquals(List.of("CB-HEALTHY", "CB-AT-MIN"), serials(recommendation));
    }

    @Test
    @DisplayName("Excludes vehicles without a battery reading")
    @Requirement("MT-36")
    void excludesVehiclesWithoutBatteryReading() {
        VehicleCandidate withoutReading = candidate(
                1L, "CB-NO-READING", 60, 20, null, true, false, false, false, VehicleStatus.AVAILABLE);
        VehicleCandidate withReading = candidate(2L, "CB-READING", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(withoutReading, withReading));

        assertEquals(List.of("CB-READING"), serials(recommendation));
    }

    @Test
    @DisplayName("Excludes vehicles with pending maintenance or a maintenance status")
    @Requirement("MT-36")
    void excludesVehiclesUnderMaintenance() {
        VehicleCandidate pendingFlag = candidate(
                1L, "CB-FLAG", 60, 20, 80.0, true, false, true, false, VehicleStatus.AVAILABLE);
        VehicleCandidate maintenanceStatus = candidate(
                2L, "CB-STATUS", 60, 20, 80.0, true, false, false, false, VehicleStatus.MAINTENANCE);
        VehicleCandidate healthy = candidate(3L, "CB-HEALTHY", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(pendingFlag, maintenanceStatus, healthy));

        assertEquals(List.of("CB-HEALTHY"), serials(recommendation));
    }

    @Test
    @DisplayName("Excludes inactive, deleted and non-available vehicles")
    @Requirement("MT-36")
    void excludesUnavailableVehicles() {
        VehicleCandidate inactive = candidate(
                1L, "CB-INACTIVE", 60, 20, 80.0, false, false, false, false, VehicleStatus.AVAILABLE);
        VehicleCandidate deleted = candidate(
                2L, "CB-DELETED", 60, 20, 80.0, true, true, false, false, VehicleStatus.AVAILABLE);
        VehicleCandidate reserved = candidate(
                3L, "CB-RESERVED", 60, 20, 80.0, true, false, false, false, VehicleStatus.RESERVED);
        VehicleCandidate inUse = candidate(
                4L, "CB-IN-USE", 60, 20, 80.0, true, false, false, false, VehicleStatus.IN_USE);
        VehicleCandidate outOfService = candidate(
                5L, "CB-OUT", 60, 20, 80.0, true, false, false, false, VehicleStatus.OUT_OF_SERVICE);
        VehicleCandidate available = candidate(6L, "CB-AVAILABLE", 60, 20, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY,
                List.of(inactive, deleted, reserved, inUse, outOfService, available));

        assertEquals(List.of("CB-AVAILABLE"), serials(recommendation));
    }

    @Test
    @DisplayName("Names the load requirement when no vehicle can carry it, e.g. 120 kg")
    @Requirement("MT-36")
    void namesUnmetLoadRequirement() {
        RecommendationCriteria heavyTask = new RecommendationCriteria(120, 12);

        Recommendation recommendation = engine.recommend(
                heavyTask, MIN_BATTERY,
                List.of(candidate(1L, "CB-60", 60, 48, 80.0),
                        candidate(2L, "TR-80", 80, 35, 90.0)));

        assertFalse(recommendation.hasVehicles());
        assertEquals(List.of(UnmetRequirement.LOAD), recommendation.unmetRequirements());
        assertEquals("No available vehicle can carry 120 kg.", recommendation.noMatchMessage());
    }

    @Test
    @DisplayName("Names the distance requirement when no vehicle can cover it")
    @Requirement("MT-36")
    void namesUnmetDistanceRequirement() {
        RecommendationCriteria longTask = new RecommendationCriteria(50, 60);

        Recommendation recommendation = engine.recommend(
                longTask, MIN_BATTERY,
                List.of(candidate(1L, "CB-60", 60, 48, 80.0),
                        candidate(2L, "TR-80", 80, 35, 90.0)));

        assertFalse(recommendation.hasVehicles());
        assertEquals(List.of(UnmetRequirement.DISTANCE), recommendation.unmetRequirements());
        assertEquals("No available vehicle can cover 60 km.", recommendation.noMatchMessage());
    }

    @Test
    @DisplayName("Names every requirement that no available vehicle can meet")
    @Requirement("MT-36")
    void namesBothUnmetRequirements() {
        RecommendationCriteria demandingTask = new RecommendationCriteria(120, 60);

        Recommendation recommendation = engine.recommend(
                demandingTask, MIN_BATTERY,
                List.of(candidate(1L, "CB-60", 60, 48, 80.0),
                        candidate(2L, "TR-80", 80, 35, 90.0)));

        assertFalse(recommendation.hasVehicles());
        assertEquals(List.of(UnmetRequirement.LOAD, UnmetRequirement.DISTANCE),
                recommendation.unmetRequirements());
        assertEquals("No available vehicle can carry 120 kg or cover 60 km.", recommendation.noMatchMessage());
    }

    @Test
    @DisplayName("Reports no specific unmet requirement when each is met by a different vehicle")
    @Requirement("MT-36")
    void reportsOnlyRequirementsNoAvailableVehicleMeets() {
        VehicleCandidate strongButShort = candidate(1L, "CB-STRONG", 60, 10, 80.0);
        VehicleCandidate weakButLong = candidate(2L, "EB-LONG", 40, 48, 80.0);

        Recommendation recommendation = engine.recommend(
                TASK, MIN_BATTERY, List.of(strongButShort, weakButLong));

        assertFalse(recommendation.hasVehicles());
        assertTrue(recommendation.unmetRequirements().isEmpty());
        assertEquals("No available vehicle meets all the requirements.", recommendation.noMatchMessage());
    }

    @Test
    @DisplayName("Does not count unsuitable vehicles when naming unmet requirements")
    @Requirement("MT-36")
    void ignoresUnsuitableVehiclesWhenNamingUnmetRequirements() {
        VehicleCandidate lowBatteryTricycle = candidate(
                1L, "TR-LOW", 120, 48, 10.0, true, false, false, false, VehicleStatus.AVAILABLE);

        Recommendation recommendation = engine.recommend(
                new RecommendationCriteria(100, 12), MIN_BATTERY, List.of(lowBatteryTricycle));

        assertEquals(List.of(UnmetRequirement.LOAD, UnmetRequirement.DISTANCE),
                recommendation.unmetRequirements());
        assertEquals("No available vehicle can carry 100 kg or cover 12 km.", recommendation.noMatchMessage());
    }

    @Test
    @DisplayName("Produces the same ranking regardless of the candidate order")
    @Requirement("MT-36")
    void isDeterministicRegardlessOfCandidateOrder() {
        List<VehicleCandidate> candidates = new ArrayList<>(List.of(
                candidate(1L, "CB-60", 60, 48, 80.0),
                candidate(2L, "TR-80", 80, 35, 90.0),
                candidate(3L, "CB-50", 50, 40, 70.0),
                candidate(4L, "EB-15", 15, 40, 95.0)));
        List<String> expected = List.of("CB-50", "CB-60", "TR-80");

        Collections.shuffle(candidates);

        assertEquals(expected, serials(engine.recommend(TASK, MIN_BATTERY, candidates)));
    }

    @Test
    @DisplayName("Rejects a missing recommendation criteria")
    @Requirement("MT-36")
    void rejectsNullCriteria() {
        assertThrows(NullPointerException.class,
                () -> engine.recommend(null, MIN_BATTERY, List.of()));
    }

    @Test
    @DisplayName("Rejects a missing candidate list")
    @Requirement("MT-36")
    void rejectsNullCandidateList() {
        assertThrows(NullPointerException.class,
                () -> engine.recommend(TASK, MIN_BATTERY, null));
    }

    @Test
    @DisplayName("Rejects a null candidate element")
    @Requirement("MT-36")
    void rejectsNullCandidateElement() {
        List<VehicleCandidate> candidates = new ArrayList<>();
        candidates.add(candidate(1L, "CB-60", 60, 20, 80.0));
        candidates.add(null);

        assertThrows(IllegalArgumentException.class,
                () -> engine.recommend(TASK, MIN_BATTERY, candidates));
    }

    @Test
    @DisplayName("Rejects a non-positive required load")
    @Requirement("MT-36")
    void rejectsNonPositiveRequiredLoad() {
        assertThrows(IllegalArgumentException.class, () -> new RecommendationCriteria(0, 12));
        assertThrows(IllegalArgumentException.class, () -> new RecommendationCriteria(-1, 12));
    }

    @Test
    @DisplayName("Rejects a non-positive required distance")
    @Requirement("MT-36")
    void rejectsNonPositiveRequiredDistance() {
        assertThrows(IllegalArgumentException.class, () -> new RecommendationCriteria(50, 0));
        assertThrows(IllegalArgumentException.class, () -> new RecommendationCriteria(50, -1));
    }

    @Test
    @DisplayName("Rejects a minimum battery outside 0 to 100")
    @Requirement("MT-36")
    void rejectsInvalidMinimumBattery() {
        assertThrows(IllegalArgumentException.class,
                () -> engine.recommend(TASK, -1.0, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> engine.recommend(TASK, 100.1, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> engine.recommend(TASK, Double.NaN, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> engine.recommend(TASK, Double.POSITIVE_INFINITY, List.of()));
    }

    private static List<String> serials(Recommendation recommendation) {
        return recommendation.vehicles().stream().map(VehicleCandidate::uniqueSerial).toList();
    }

    private static VehicleCandidate candidate(
            long id, String uniqueSerial, int maxLoadKg, int autonomyKm, double batteryPercent) {
        return candidate(id, uniqueSerial, maxLoadKg, autonomyKm, batteryPercent,
                true, false, false, false, VehicleStatus.AVAILABLE);
    }

    private static VehicleCandidate candidate(
            long id,
            String uniqueSerial,
            int maxLoadKg,
            int autonomyKm,
            Double batteryPercent,
            boolean active,
            boolean deleted,
            boolean pendingMaintenance,
            boolean restrictedForTeam,
            VehicleStatus status) {
        return new VehicleCandidate(
                id, uniqueSerial, maxLoadKg, autonomyKm, batteryPercent,
                active, deleted, pendingMaintenance, restrictedForTeam, status);
    }
}
