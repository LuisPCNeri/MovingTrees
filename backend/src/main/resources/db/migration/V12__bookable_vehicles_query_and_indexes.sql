ALTER TABLE vehicle
    ADD COLUMN battery_percent DOUBLE PRECISION,
    ADD COLUMN pending_maintenance BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT ck_vehicle_battery_percent
        CHECK (battery_percent IS NULL OR (battery_percent >= 0 AND battery_percent <= 100));

CREATE INDEX ix_vehicle_bookable_lookup
    ON vehicle (municipality_id, hub_id, vehicle_type_id, battery_percent)
    WHERE deleted = FALSE
      AND active = TRUE
      AND status = 'AVAILABLE'
      AND pending_maintenance = FALSE;

CREATE INDEX ix_vehicle_bookable_battery
    ON vehicle (municipality_id, battery_percent)
    WHERE deleted = FALSE
      AND active = TRUE
      AND status = 'AVAILABLE'
      AND pending_maintenance = FALSE;

CREATE INDEX ix_vehicle_municipality_maintenance
    ON vehicle (municipality_id, pending_maintenance, status)
    WHERE deleted = FALSE;

CREATE INDEX ix_vehicle_type_municipality_specs
    ON vehicle_type (municipality_id, max_load, autonomy);

CREATE INDEX ix_vehicle_type_municipality_autonomy
    ON vehicle_type (municipality_id, autonomy);
