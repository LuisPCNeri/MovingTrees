package pt.ua.MovingTree.dtos;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import pt.ua.MovingTree.entities.Municipality;

public record PaymentConfiguration(
        @NotNull @DecimalMin(value = "0.00") BigDecimal depositAmount,
        @NotNull @DecimalMin(value = "0.00") BigDecimal overtimeRatePerMinute) {
    public static PaymentConfiguration from(Municipality municipality) {
        return new PaymentConfiguration(
                municipality.getDepositAmount(), municipality.getOvertimeRatePerMinute());
    }
}
