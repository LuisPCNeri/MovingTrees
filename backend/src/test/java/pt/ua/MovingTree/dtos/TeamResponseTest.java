package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Team;

class TeamResponseTest {
    @Test
    @DisplayName("Maps team id and name")
    void mapsTeamIdAndName() {
        Team team = new Team(new Municipality("Mapping municipality"), "Maintenance");
        ReflectionTestUtils.setField(team, "id", 42L);

        TeamResponse response = TeamResponse.from(team);

        assertEquals(42L, response.id());
        assertEquals("Maintenance", response.name());
    }
}
