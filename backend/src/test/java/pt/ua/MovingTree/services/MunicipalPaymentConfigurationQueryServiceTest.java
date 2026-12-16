package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Municipal payment configuration query service tests")
class MunicipalPaymentConfigurationQueryServiceTest {
    @Mock
    private MunicipalityRepository municipalityRepository;
    @Mock
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Maps the caller municipality payment configuration")
    void mapsTheMunicipalityPaymentConfiguration() {
        Municipality municipality = new Municipality("test-municipality");
        municipality.updatePaymentConfiguration(new BigDecimal("12.50"), new BigDecimal("0.75"));
        ReflectionTestUtils.setField(municipality, "id", 41L);
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(41L);
        when(municipalityRepository.findById(41L)).thenReturn(Optional.of(municipality));

        var response = new MunicipalPaymentConfigurationQueryService(municipalityRepository, callerGuard)
                .getMine();

        assertEquals(new BigDecimal("12.50"), response.depositAmount());
        assertEquals(new BigDecimal("0.75"), response.overtimeRatePerMinute());
    }
}
