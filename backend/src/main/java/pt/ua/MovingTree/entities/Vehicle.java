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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import org.hibernate.annotations.Filter;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.enums.VehicleStatus;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import pt.ua.MovingTree.security.MunicipalityFilter;

@Entity
@Table(name = "vehicle", uniqueConstraints = @UniqueConstraint(
        name = "uq_vehicle_unique_serial", columnNames = "unique_serial"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Filter(name = MunicipalityFilter.NAME, deduceAliasInjectionPoints = false, condition = MunicipalityFilter.DIRECT_CONDITION)
public class Vehicle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "unique_serial", nullable = false, length = 100)
    private String uniqueSerial;

    @ManyToOne(optional = false)
    @JoinColumn(name = "vehicle_type_id", nullable = false)
    private VehicleType vehicleType;

    @ManyToOne
    @JoinColumn(name = "hub_id")
    private Hub hub;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private VehicleStatus status;

    @Column(name = "deleted", nullable = false)
    private boolean deleted;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "battery_percent")
    private Double batteryPercent;

    @Column(name = "pending_maintenance", nullable = false)
    private boolean pendingMaintenance;

    @ManyToOne(optional = false)
    @JoinColumn(name = "municipality_id", nullable = false, updatable = false)
    private Municipality municipality;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_event_type", length = 20)
    private TelemetryEventType lastEventType;

    @Column(name = "gps_latitude")
    private Double gpsLatitude;

    @Column(name = "gps_longitude")
    private Double gpsLongitude;

    @Column(name = "gps_hub_id", length = 100)
    private String gpsHubId;

    @Column(name = "gps_moving")
    private Boolean gpsMoving;

    @Column(name = "locked")
    private Boolean locked;

    @Column(name = "last_fault_type", length = 50)
    private String lastFaultType;

    @Column(name = "last_fault_severity", length = 20)
    private String lastFaultSeverity;

    public Vehicle(String uniqueSerial, VehicleType vehicleType, Hub hub, VehicleStatus status, Municipality municipality) {
        this.uniqueSerial = uniqueSerial;
        this.vehicleType = vehicleType;
        this.hub = hub;
        this.status = status;
        this.municipality = municipality;
        this.deleted = false;
        this.active = true;
        this.batteryPercent = null;
        this.pendingMaintenance = false;
    }

    public void updateBatteryPercent(Double batteryPercent) {
        this.batteryPercent = batteryPercent;
    }

    public void markPendingMaintenance(boolean pendingMaintenance) {
        this.pendingMaintenance = pendingMaintenance;
    }

    public void softDelete() {
        this.deleted = true;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public void transferTo(Hub hub) {
        this.hub = hub;
    }

    public void update(String uniqueSerial, VehicleType vehicleType, Hub hub) {
        this.uniqueSerial = uniqueSerial;
        this.vehicleType = vehicleType;
        this.hub = hub;
    }

    public void changeStatus(VehicleStatus status) {
        this.status = status;
    }

    public void markTelemetrySeen(Instant seenAt, TelemetryEventType eventType) {
        this.lastSeenAt = seenAt;
        this.lastEventType = eventType;
    }

    public void updateTelemetryBattery(double batteryPercent) {
        this.batteryPercent = batteryPercent;
    }

    public void updateTelemetryLocation(
            double latitude, double longitude, String hubId, boolean moving) {
        this.gpsLatitude = latitude;
        this.gpsLongitude = longitude;
        this.gpsHubId = hubId;
        this.gpsMoving = moving;
    }

    public void updateTelemetryLock(boolean locked) {
        this.locked = locked;
    }

    public void updateTelemetryFault(String faultType, String severity) {
        this.lastFaultType = faultType;
        this.lastFaultSeverity = severity;
    }

    public void clearTelemetryFault() {
        this.lastFaultType = null;
        this.lastFaultSeverity = null;
    }
}
