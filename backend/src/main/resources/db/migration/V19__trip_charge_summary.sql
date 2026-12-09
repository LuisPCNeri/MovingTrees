ALTER TABLE reservation
    ADD COLUMN deposit_charge NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN overtime_charge NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_reservation_deposit_charge CHECK (deposit_charge >= 0),
    ADD CONSTRAINT ck_reservation_overtime_charge CHECK (overtime_charge >= 0);

CREATE VIEW trip_charge_summary AS
SELECT reservation.id AS trip_id,
       reservation.municipality_id,
       reservation.user_id,
       reservation.vehicle_id,
       vehicle.hub_id,
       reservation.status,
       reservation.start_at,
       reservation.end_at,
       reservation.deposit_charge,
       reservation.overtime_charge,
       reservation.deposit_charge + reservation.overtime_charge AS total_charge
FROM reservation
JOIN vehicle ON vehicle.id = reservation.vehicle_id;
