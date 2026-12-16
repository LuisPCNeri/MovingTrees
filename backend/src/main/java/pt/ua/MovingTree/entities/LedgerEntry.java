package pt.ua.MovingTree.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Collections;
import java.util.LinkedHashMap;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import pt.ua.MovingTree.enums.LedgerEntryType;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "ledger_entry")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class LedgerEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @ManyToOne(optional = false)
    @JoinColumn(name = "team_account_id", nullable = false, updatable = false)
    private TeamPaymentAccount teamAccount;

    @ManyToOne(optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @ManyToOne(optional = false)
    @JoinColumn(name = "worker_id", nullable = false, updatable = false)
    private AppUser worker;

    @ManyToOne(optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne
    @JoinColumn(name = "rule_version_id", updatable = false)
    private MunicipalRuleVersion ruleVersion;

    @ManyToOne
    @JoinColumn(name = "reservation_id", updatable = false)
    private Reservation reservation;

    @ManyToOne
    @JoinColumn(name = "trip_id", updatable = false)
    private Trip trip;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, updatable = false, length = 30)
    private LedgerEntryType type;

    @Column(name = "amount", nullable = false, updatable = false)
    private BigDecimal amount;

    @Column(name = "test_transaction", nullable = false, updatable = false)
    private boolean testTransaction;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "rule_snapshot", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> ruleSnapshot;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public LedgerEntry(
            TeamPaymentAccount teamAccount,
            AppUser worker,
            Vehicle vehicle,
            Reservation reservation,
            Trip trip,
            LedgerEntryType type,
            BigDecimal amount,
            Map<String, Object> ruleSnapshot) {
        this.municipality = teamAccount.getMunicipality();
        this.teamAccount = teamAccount;
        this.team = teamAccount.getTeam();
        this.worker = worker;
        this.vehicle = vehicle;
        this.ruleVersion = reservation == null ? null : reservation.getRuleVersion();
        this.reservation = reservation;
        this.trip = trip;
        this.type = type;
        this.amount = amount;
        this.testTransaction = true;
        this.ruleSnapshot = Collections.unmodifiableMap(new LinkedHashMap<>(ruleSnapshot));
    }
}
