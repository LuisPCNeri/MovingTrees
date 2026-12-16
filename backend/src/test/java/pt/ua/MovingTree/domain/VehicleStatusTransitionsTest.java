package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleStatusTransitionException;

class VehicleStatusTransitionsTest {
    private static final Set<String> VALID = Set.of(
            "AVAILABLE>RESERVED",
            "AVAILABLE>MAINTENANCE",
            "AVAILABLE>OUT_OF_SERVICE",
            "RESERVED>IN_USE",
            "RESERVED>AVAILABLE",
            "IN_USE>AVAILABLE",
            "IN_USE>MAINTENANCE",
            "MAINTENANCE>OUT_OF_SERVICE");

    @ParameterizedTest(name = "{0} -> {1} is {2}")
    @MethodSource("allTransitions")
    @DisplayName("Validates every lifecycle transition")
    @Requirement("MT-32")
    void validatesEveryLifecycleTransition(VehicleStatus from, VehicleStatus to, boolean allowed) {
        assertEquals(allowed, VehicleStatusTransitions.isAllowed(from, to));

        if (allowed) {
            assertTrue(VehicleStatusTransitions.isAllowed(from, to));
            assertDoesNotThrow(() -> VehicleStatusTransitions.validate(from, to));
            return;
        }

        assertFalse(VehicleStatusTransitions.isAllowed(from, to));
        InvalidVehicleStatusTransitionException exception = assertThrows(
                InvalidVehicleStatusTransitionException.class,
                () -> VehicleStatusTransitions.validate(from, to));
        assertEquals(from, exception.getFromStatus());
        assertEquals(to, exception.getToStatus());
        assertEquals("Invalid vehicle status transition: " + from + " -> " + to, exception.getMessage());
    }

    private static Stream<Arguments> allTransitions() {
        List<Arguments> transitions = new ArrayList<>();
        for (VehicleStatus from : VehicleStatus.values()) {
            for (VehicleStatus to : VehicleStatus.values()) {
                transitions.add(Arguments.of(from, to, VALID.contains(from + ">" + to)));
            }
        }
        return transitions.stream();
    }
}
