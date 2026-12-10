package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.LedgerEntry;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.entities.TeamPaymentAccount;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.LedgerEntryType;

class PaymentMovementResponseTest {
    @Test
    void mapsMovementAndRelatedDisplayFields() {
        Municipality municipality = new Municipality("Lisboa");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        Team team = new Team(municipality, "Mobility");
        ReflectionTestUtils.setField(team, "id", 2L);
        TeamPaymentAccount account = new TeamPaymentAccount(municipality, team);
        AppUser worker = new AppUser(municipality, team, "Ana", "ana", "hash", AppUserRole.FIELD_WORKER);
        ReflectionTestUtils.setField(worker, "id", 3L);
        Vehicle vehicle = org.mockito.Mockito.mock(Vehicle.class);
        org.mockito.Mockito.when(vehicle.getId()).thenReturn(4L);
        org.mockito.Mockito.when(vehicle.getUniqueSerial()).thenReturn("MT-004");
        LedgerEntry entry = new LedgerEntry(account, worker, vehicle, null, null,
                LedgerEntryType.DEPOSIT_HOLD, new BigDecimal("25.50"), Map.of("rule", "deposit"));
        ReflectionTestUtils.setField(entry, "id", 5L);
        ReflectionTestUtils.setField(entry, "createdAt", Instant.parse("2026-03-10T12:30:00Z"));

        PaymentMovementResponse response = PaymentMovementResponse.from(entry);

        assertEquals(5L, response.id());
        assertEquals(2L, response.teamId());
        assertEquals("Mobility", response.teamName());
        assertEquals(3L, response.workerId());
        assertEquals("Ana", response.workerName());
        assertEquals(4L, response.vehicleId());
        assertEquals("MT-004", response.vehicleSerial());
        assertEquals(Instant.parse("2026-03-10T12:30:00Z"), response.date());
        assertEquals(LedgerEntryType.DEPOSIT_HOLD, response.type());
        assertEquals(new BigDecimal("25.50"), response.amount());
        assertTrue(response.testTransaction());
    }
}
