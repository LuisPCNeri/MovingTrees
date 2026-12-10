package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import pt.ua.MovingTree.entities.Municipality;

public record PaymentConfigurationResponse(BigDecimal depositAmount, BigDecimal overtimeRatePerMinute) {
    public static PaymentConfigurationResponse from(Municipality municipality) {
        return new PaymentConfigurationResponse(
                municipality.getDepositAmount(), municipality.getOvertimeRatePerMinute());
    }
}
