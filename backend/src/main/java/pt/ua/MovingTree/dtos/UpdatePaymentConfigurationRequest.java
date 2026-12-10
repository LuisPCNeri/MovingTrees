package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpdatePaymentConfigurationRequest(
        @NotNull @DecimalMin(value = "0.00") BigDecimal depositAmount,
        @NotNull @DecimalMin(value = "0.00") BigDecimal overtimeRatePerMinute) {
}
