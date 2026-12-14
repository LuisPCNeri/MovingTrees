package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.UpdateMunicipalRulesRequest;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MunicipalRuleTeamVehicleTypeRepository;
import pt.ua.MovingTree.repositories.MunicipalRuleVersionRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.TeamRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Municipal rules service tests")
class MunicipalRulesServiceTest {
    private static final Instant NOW = Instant.parse("2035-02-01T10:00:00Z");
    @Mock
    private MunicipalRuleVersionRepository versionRepository;
    @Mock
    private MunicipalRuleTeamVehicleTypeRepository restrictionRepository;
    @Mock
    private MunicipalityRepository municipalityRepository;
    @Mock
    private TeamRepository teamRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private HubOccupancyMonitor occupancyMonitor;
    @Mock
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Creates a new version while leaving other municipal data untouched")
    void createsNewVersionForCallerMunicipality() {
        Municipality municipality = new Municipality("caller-rules");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        MunicipalRuleVersion existing = new MunicipalRuleVersion(
                municipality, 1, Instant.EPOCH, 120, 25, 15, null, null,
                BigDecimal.ZERO, BigDecimal.ZERO, 90);
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(1L);
        when(versionRepository.findEffective(any(), any(), any())).thenReturn(List.of(existing));
        when(versionRepository.lastVersionNumber(1L)).thenReturn(1);
        when(municipalityRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(municipality));
        when(versionRepository.saveAndFlush(any(MunicipalRuleVersion.class))).thenAnswer(invocation -> {
            MunicipalRuleVersion created = invocation.getArgument(0);
            ReflectionTestUtils.setField(created, "id", 2L);
            return created;
        });
        when(municipalityRepository.save(municipality)).thenReturn(municipality);

        MunicipalRulesService service = new MunicipalRulesService(
                versionRepository, restrictionRepository, municipalityRepository, teamRepository,
                vehicleTypeRepository, hubRepository, occupancyMonitor, callerGuard,
                Clock.fixed(NOW, ZoneOffset.UTC));
        var response = service.createVersionMine(new UpdateMunicipalRulesRequest(
                180, 30, 20, 2, 5, new BigDecimal("12.00"), new BigDecimal("0.50"), 90, List.of()));

        assertEquals(2, response.version());
        assertEquals(new BigDecimal("12.00"), response.depositAmount());
        assertEquals(120, existing.getMaxTripDurationMinutes());
        assertEquals(BigDecimal.ZERO, existing.getDepositAmount());
        verify(restrictionRepository).replaceForVersion(2L, 1L, List.of());
        verify(municipalityRepository).save(municipality);
    }
}
