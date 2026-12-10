package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.UpdatePaymentConfigurationRequest;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Municipal payment configuration update service tests")
class MunicipalPaymentConfigurationUpdateServiceTest {
    @Mock
    private MunicipalityRepository municipalityRepository;
    @Mock
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Updates payment values only on the caller's municipality")
    void updatesOnlyCallerMunicipality() {
        Municipality municipality = new Municipality("municipality-a");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(1L);
        when(municipalityRepository.findById(1L)).thenReturn(Optional.of(municipality));
        when(municipalityRepository.save(municipality)).thenReturn(municipality);

        var response = new MunicipalPaymentConfigurationUpdateService(municipalityRepository, callerGuard)
                .updateMine(new UpdatePaymentConfigurationRequest(
                        new BigDecimal("15.00"), new BigDecimal("0.25")));

        assertEquals(new BigDecimal("15.00"), response.depositAmount());
        assertEquals(new BigDecimal("0.25"), response.overtimeRatePerMinute());
        verify(municipalityRepository).save(municipality);
    }
}
