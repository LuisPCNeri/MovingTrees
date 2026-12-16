ALTER TABLE vehicle DROP CONSTRAINT ck_vehicle_status;

ALTER TABLE vehicle
    ADD CONSTRAINT ck_vehicle_status
    CHECK (status IN ('AVAILABLE', 'RESERVED', 'IN_USE', 'MAINTENANCE', 'OUT_OF_SERVICE'));
