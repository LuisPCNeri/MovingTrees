package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Municipal rules request validation tests")
class MunicipalRulesRequestValidationTest {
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
    @DisplayName("Rejects zero trip duration and negative payment values")
    void rejectsZeroDurationAndNegativeAmounts() {
        UpdateMunicipalRulesRequest request = new UpdateMunicipalRulesRequest(
                0, 25, 15, 0, 5, new BigDecimal("-0.01"), BigDecimal.ZERO, 90, List.of());

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("Accepts zero payment rates and valid configured rules")
    void acceptsZeroPaymentRates() {
        UpdateMunicipalRulesRequest request = new UpdateMunicipalRulesRequest(
                120, 25, 15, 0, 5, BigDecimal.ZERO, BigDecimal.ZERO, 90, List.of());

        assertTrue(validator.validate(request).isEmpty());
    }
}
