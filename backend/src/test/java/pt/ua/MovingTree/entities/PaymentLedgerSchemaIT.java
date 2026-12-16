package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import pt.ua.MovingTree.repositories.LedgerEntryRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Payment ledger schema integration tests")
class PaymentLedgerSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LedgerEntryRepository ledgerRepository;

    @Test
    @DisplayName("Migration creates municipal payment configuration and team ledger")
    void createsPaymentSchemaAndIsolatesQueriesByMunicipality() {
        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from information_schema.columns
                    where table_schema = current_schema() and table_name = 'municipality'
                      and column_name = 'deposit_amount')
                """, Boolean.class));
        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from information_schema.columns
                    where table_schema = current_schema() and table_name = 'municipality'
                      and column_name = 'overtime_rate_per_minute')
                """, Boolean.class));
        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from pg_constraint where conrelid = 'ledger_entry'::regclass
                    and conname = 'ck_ledger_entry_amount_non_zero')
                """, Boolean.class));
        assertTrue(jdbc.queryForObject("""
                select is_nullable = 'NO' from information_schema.columns
                where table_schema = current_schema() and table_name = 'ledger_entry'
                  and column_name = 'test_transaction'
                """, Boolean.class));

        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from pg_indexes where schemaname = current_schema()
                    and tablename = 'ledger_entry' and indexname = 'ix_ledger_municipality_created')
                """, Boolean.class));
        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from pg_indexes where schemaname = current_schema()
                    and tablename = 'ledger_entry' and indexname = 'ix_ledger_municipality_team_created')
                """, Boolean.class));

        Fixture firstTeam = fixture("payment-a");
        Fixture otherTeam = fixtureWithTeam(firstTeam, "payment-a-other-team");
        Fixture secondMunicipality = fixture("payment-b");
        Instant periodStart = Instant.parse("2026-04-01T00:00:00Z");
        Instant periodEnd = periodStart.plus(7, ChronoUnit.DAYS);
        insertEntry(firstTeam, "10.00", true, periodStart.plus(1, ChronoUnit.DAYS));
        insertEntry(firstTeam, "20.00", true, periodEnd.plus(1, ChronoUnit.DAYS));
        insertEntry(otherTeam, "30.00", true, periodStart.plus(2, ChronoUnit.DAYS));
        insertEntry(secondMunicipality, "40.00", true, periodStart.plus(3, ChronoUnit.DAYS));

        var pageRequest = org.springframework.data.domain.PageRequest.of(0, 20);
        assertEquals(2, ledgerRepository.findForMunicipality(
                firstTeam.municipalityId(), null, periodStart, periodEnd, pageRequest).getTotalElements());
        assertEquals(1, ledgerRepository.findForMunicipality(
                firstTeam.municipalityId(), firstTeam.teamId(), periodStart, periodEnd, pageRequest)
                .getTotalElements());
        assertEquals(1, ledgerRepository.findForMunicipality(
                secondMunicipality.municipalityId(), null, periodStart, periodEnd, pageRequest)
                .getTotalElements());

        assertThrows(DataIntegrityViolationException.class,
                () -> insertEntry(firstTeam, "0.00", true, periodStart));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertEntry(firstTeam, "1.00", null, periodStart));
    }

    private Fixture fixture(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, ?) returning id
                """, Long.class, municipalityId, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix);
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix, typeId, hubId, municipalityId);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        long accountId = jdbc.queryForObject("""
                insert into team_payment_account (municipality_id, team_id) values (?, ?) returning id
                """, Long.class, municipalityId, teamId);
        return new Fixture(municipalityId, teamId, workerId, vehicleId, accountId);
    }

    private Fixture fixtureWithTeam(Fixture original, String suffix) {
        long teamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, ?) returning id
                """, Long.class, original.municipalityId(), suffix);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, original.municipalityId(), teamId, suffix, suffix);
        long accountId = jdbc.queryForObject("""
                insert into team_payment_account (municipality_id, team_id) values (?, ?) returning id
                """, Long.class, original.municipalityId(), teamId);
        return new Fixture(original.municipalityId(), teamId, workerId, original.vehicleId(), accountId);
    }

    private void insertEntry(Fixture fixture, String amount, Boolean testTransaction, Instant createdAt) {
        jdbc.update("""
                insert into ledger_entry (
                    municipality_id, team_account_id, team_id, worker_id, vehicle_id,
                    entry_type, amount, test_transaction, rule_snapshot, created_at
                ) values (?, ?, ?, ?, ?, 'DEPOSIT_HOLD', ?, ?, '{}'::jsonb, ?)
                """, fixture.municipalityId(), fixture.accountId(), fixture.teamId(), fixture.workerId(),
                fixture.vehicleId(), new java.math.BigDecimal(amount), testTransaction, Timestamp.from(createdAt));
    }

    private record Fixture(long municipalityId, long teamId, long workerId, long vehicleId, long accountId) {
    }
}
