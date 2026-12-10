package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.domain.BatteryRuleEvaluator.BatteryRuleEvaluation;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.AvailabilityStatus;

@DisplayName("Battery rule evaluator")
class BatteryRuleEvaluatorTest {
    private static final int MINIMUM = 25;

    private final BatteryRuleEvaluator evaluator = new BatteryRuleEvaluator();

    @Test
    @DisplayName("Blocks a vehicle when a reading falls from 40% to 18% with a 25% minimum")
    @Requirement("MT-45")
    void blocksWhenReadingFallsBelowMinimum() {
        BatteryRuleEvaluation evaluation = evaluator.evaluate(40.0, 18.0, MINIMUM);

        assertTrue(evaluation.belowMinimum());
        assertTrue(evaluation.changesAvailability());
        assertEquals(AvailabilityStatus.UNAVAILABLE, evaluation.targetAvailability());
    }

    @Test
    @DisplayName("Compares readings of 24%, 25% and 26% against the 25% minimum")
    @Requirement("MT-45")
    void comparesReadingsAroundTheMinimum() {
        BatteryRuleEvaluation below = evaluator.evaluate(40.0, 24.0, MINIMUM);
        BatteryRuleEvaluation atMinimum = evaluator.evaluate(40.0, 25.0, MINIMUM);
        BatteryRuleEvaluation above = evaluator.evaluate(40.0, 26.0, MINIMUM);

        assertTrue(below.belowMinimum());
        assertEquals(AvailabilityStatus.UNAVAILABLE, below.targetAvailability());

        assertFalse(atMinimum.belowMinimum());
        assertFalse(atMinimum.changesAvailability());
        assertNull(atMinimum.targetAvailability());

        assertFalse(above.belowMinimum());
        assertFalse(above.changesAvailability());
        assertNull(above.targetAvailability());
    }

    @Test
    @DisplayName("Restores availability when a blocked vehicle recovers to 60%")
    @Requirement("MT-45")
    void restoresAvailabilityWhenReadingRecovers() {
        BatteryRuleEvaluation evaluation = evaluator.evaluate(18.0, 60.0, MINIMUM);

        assertFalse(evaluation.belowMinimum());
        assertTrue(evaluation.changesAvailability());
        assertEquals(AvailabilityStatus.AVAILABLE, evaluation.targetAvailability());
    }

    @Test
    @DisplayName("Uses the minimum configured for each municipality")
    @Requirement("MT-45")
    void usesEachMunicipalityMinimum() {
        Municipality lisbon = new Municipality("Lisbon");
        Municipality porto = new Municipality("Porto");
        porto.updateReservationRules(120, 30, 15);

        BatteryRuleEvaluation lisbonEvaluation = evaluator.evaluate(
                26.0, lisbon.getMinReservationBatteryPercent());
        BatteryRuleEvaluation portoEvaluation = evaluator.evaluate(
                26.0, porto.getMinReservationBatteryPercent());

        assertFalse(lisbonEvaluation.belowMinimum());
        assertFalse(lisbonEvaluation.changesAvailability());

        assertTrue(portoEvaluation.belowMinimum());
        assertEquals(AvailabilityStatus.UNAVAILABLE, portoEvaluation.targetAvailability());
    }

    @Test
    @DisplayName("Blocks on the first reading when it is below the minimum")
    @Requirement("MT-45")
    void blocksFirstReadingBelowMinimum() {
        BatteryRuleEvaluation evaluation = evaluator.evaluate(18.0, MINIMUM);

        assertTrue(evaluation.belowMinimum());
        assertEquals(AvailabilityStatus.UNAVAILABLE, evaluation.targetAvailability());
    }

    @Test
    @DisplayName("Does not change availability on a first reading above the minimum")
    @Requirement("MT-45")
    void ignoresFirstReadingAboveMinimum() {
        BatteryRuleEvaluation evaluation = evaluator.evaluate(60.0, MINIMUM);

        assertFalse(evaluation.belowMinimum());
        assertFalse(evaluation.changesAvailability());
    }

    @Test
    @DisplayName("Keeps availability unchanged while consecutive readings stay above the minimum")
    @Requirement("MT-45")
    void keepsAvailabilityWhenReadingsStayAboveMinimum() {
        BatteryRuleEvaluation evaluation = evaluator.evaluate(40.0, 30.0, MINIMUM);

        assertFalse(evaluation.belowMinimum());
        assertFalse(evaluation.changesAvailability());
    }

    @Test
    @DisplayName("Keeps the blocked state while consecutive readings stay below the minimum")
    @Requirement("MT-45")
    void keepsBlockedWhenReadingsStayBelowMinimum() {
        BatteryRuleEvaluation evaluation = evaluator.evaluate(18.0, 20.0, MINIMUM);

        assertTrue(evaluation.belowMinimum());
        assertFalse(evaluation.changesAvailability());
    }

    @Test
    @DisplayName("Restores exactly at the minimum and blocks just below it")
    @Requirement("MT-45")
    void treatsTheMinimumAsInclusive() {
        assertEquals(
                AvailabilityStatus.AVAILABLE,
                evaluator.evaluate(18.0, 25.0, MINIMUM).targetAvailability());
        assertEquals(
                AvailabilityStatus.UNAVAILABLE,
                evaluator.evaluate(26.0, 24.9, MINIMUM).targetAvailability());
        assertTrue(evaluator.isBelowMinimum(24.9, MINIMUM));
        assertFalse(evaluator.isBelowMinimum(25.0, MINIMUM));
    }

    @Test
    @DisplayName("Rejects readings outside the valid percentage range")
    void rejectsInvalidReadings() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(-1.0, MINIMUM));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(100.1, MINIMUM));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(Double.NaN, MINIMUM));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(Double.POSITIVE_INFINITY, MINIMUM));
        assertThrows(IllegalArgumentException.class,
                () -> evaluator.evaluate(40.0, -0.1, MINIMUM));
    }

    @Test
    @DisplayName("Rejects a minimum outside the valid percentage range")
    void rejectsInvalidMinimum() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(50.0, -1));
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(50.0, 101));
    }
}
