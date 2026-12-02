ALTER TABLE hub RENAME COLUMN code TO name;

ALTER TABLE hub DROP CONSTRAINT uq_hub_municipality_code;
ALTER TABLE hub
    ADD CONSTRAINT uq_hub_municipality_name UNIQUE (name, municipality_id);
ALTER TABLE hub
    ADD COLUMN green_space BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE vehicle ALTER COLUMN hub_id DROP NOT NULL;
ALTER TABLE vehicle DROP CONSTRAINT fk_vehicle_hub;
ALTER TABLE vehicle
    ADD CONSTRAINT fk_vehicle_hub_municipality FOREIGN KEY (hub_id, municipality_id)
        REFERENCES hub (id, municipality_id) ON DELETE RESTRICT;
