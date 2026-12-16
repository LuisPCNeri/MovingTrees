package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Hub request validation tests")
class HubRequestValidationTest {
    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    @DisplayName("Rejects missing and blank required hub fields")
    void rejectsMissingAndBlankFields() {
        CreateHubRequest missing = new CreateHubRequest(null, null, null, null);
        CreateHubRequest blank = new CreateHubRequest(" ", 0.0, 0.0, true);

        assertEquals(Set.of("name", "latitude", "longitude", "greenSpace"), fields(missing));
        assertEquals(Set.of("name"), fields(blank));
    }

    @Test
    @DisplayName("Accepts valid coordinate boundaries and rejects out-of-range values")
    void validatesCoordinateRanges() {
        assertTrue(fields(new CreateHubRequest("Boundary", -90.0, 180.0, false)).isEmpty());
        assertEquals(Set.of("latitude"), fields(new CreateHubRequest("Too north", 90.01, 0.0, true)));
        assertEquals(Set.of("latitude"), fields(new CreateHubRequest("Too south", -90.01, 0.0, true)));
        assertEquals(Set.of("longitude"), fields(new CreateHubRequest("Too east", 0.0, 180.01, true)));
        assertEquals(Set.of("longitude"), fields(new CreateHubRequest("Too west", 0.0, -180.01, true)));
    }

    private Set<String> fields(CreateHubRequest request) {
        return validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }
}
