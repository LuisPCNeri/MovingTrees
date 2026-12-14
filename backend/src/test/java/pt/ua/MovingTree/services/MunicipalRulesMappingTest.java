package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.dtos.MunicipalRulesResponse;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.repositories.MunicipalRuleTeamVehicleTypeRepository.TeamRestriction;

@DisplayName("Municipal rules response mapping tests")
class MunicipalRulesMappingTest {
    @Test
    @DisplayName("Maps current rule values and restricted vehicle types into the response")
    void mapsRuleValuesAndRestrictions() {
        MunicipalRuleVersion version = new MunicipalRuleVersion(
                new Municipality("rules-mapping"), 3, Instant.parse("2035-01-01T00:00:00Z"),
                180, 30, 20, 2, 5, new BigDecimal("12.50"), new BigDecimal("0.75"), 90);

        MunicipalRulesResponse response = MunicipalRulesResponse.from(
                version, List.of(new TeamRestriction(11L, List.of(20L, 21L))));

        assertEquals(3, response.version());
        assertEquals(180, response.maxTripDurationMinutes());
        assertEquals(30, response.minimumBatteryPercent());
        assertEquals(2, response.hubMinimumOccupancy());
        assertEquals(new BigDecimal("12.50"), response.depositAmount());
        assertEquals(new MunicipalRulesResponse.RestrictedVehicleTypes(11L, List.of(20L, 21L)),
                response.restrictedVehicleTypes().getFirst());
    }
}
