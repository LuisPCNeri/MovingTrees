package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;

class VehicleTypeRequestValidationTest {
    private static Validator validator;
    private static jakarta.validation.ValidatorFactory validatorFactory;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @ParameterizedTest
    @MethodSource("numericBoundaries")
    @DisplayName("Numeric fields reject zero and negative values and accept positive values")
    void numericFieldsRejectZeroAndNegativeAndAcceptOne(String field, Integer value, boolean accepted) {
        CreateVehicleTypeRequest request = switch (field) {
            case "batteryCapacity" -> new CreateVehicleTypeRequest("E-Scooter", value, 1, 1);
            case "maxLoad" -> new CreateVehicleTypeRequest("E-Scooter", 1, value, 1);
            default -> new CreateVehicleTypeRequest("E-Scooter", 1, 1, value);
        };

        Set<String> violations = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());

        if (accepted) {
            assertTrue(violations.isEmpty());
        } else {
            assertEquals(Set.of(field), violations);
        }
    }

    @Test
    @DisplayName("Rejects a blank vehicle type name")
    void rejectsBlankName() {
        CreateVehicleTypeRequest request = new CreateVehicleTypeRequest(" ", 1, 1, 1);
        assertEquals("name", validator.validate(request).iterator().next().getPropertyPath().toString());
    }

    @Test
    @DisplayName("Accepts positive values for all numeric fields")
    void acceptsPositiveValuesForAllNumericFields() {
        CreateVehicleTypeRequest request = new CreateVehicleTypeRequest("E-Scooter", 1, 1, 1);
        assertTrue(validator.validate(request).isEmpty());
    }

    private static Stream<Arguments> numericBoundaries() {
        return Stream.of("batteryCapacity", "maxLoad", "autonomy")
                .flatMap(field -> Stream.of(
                        Arguments.of(field, 0, false),
                        Arguments.of(field, -1, false),
                        Arguments.of(field, 1, true)));
    }
}
