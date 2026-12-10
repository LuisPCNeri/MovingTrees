package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.UpdatePaymentConfigurationRequest;

@ExtendWith(MockitoExtension.class)
@DisplayName("Municipal payment configuration update service tests")
class MunicipalPaymentConfigurationUpdateServiceTest {
    @Mock
    private MunicipalRulesService municipalRulesService;

    @Test
    @DisplayName("Updates payment values only on the caller's municipality")
    void updatesOnlyCallerMunicipality() {
        when(municipalRulesService.updatePaymentConfigurationMine(
                new BigDecimal("15.00"), new BigDecimal("0.25")))
                .thenReturn(new pt.ua.MovingTree.dtos.MunicipalRulesResponse(
                        1L, 2, java.time.Instant.parse("2030-01-01T00:00:00Z"),
                        120, 25, 15, null, null, new BigDecimal("15.00"),
                        new BigDecimal("0.25"), 90, java.util.List.of()));

        var response = new MunicipalPaymentConfigurationUpdateService(municipalRulesService)
                .updateMine(new UpdatePaymentConfigurationRequest(
                        new BigDecimal("15.00"), new BigDecimal("0.25")));

        assertEquals(new BigDecimal("15.00"), response.depositAmount());
        assertEquals(new BigDecimal("0.25"), response.overtimeRatePerMinute());
        org.mockito.Mockito.verify(municipalRulesService).updatePaymentConfigurationMine(
                new BigDecimal("15.00"), new BigDecimal("0.25"));
    }
}
