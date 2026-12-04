ALTER TABLE municipality
    ADD COLUMN reservation_pickup_window_minutes INTEGER NOT NULL DEFAULT 15,
    ADD CONSTRAINT ck_municipality_reservation_pickup_window
        CHECK (reservation_pickup_window_minutes > 0);

ALTER TABLE reservation
    ADD COLUMN pickup_window_minutes_snapshot INTEGER NOT NULL DEFAULT 15,
    ADD CONSTRAINT ck_reservation_pickup_window_snapshot
        CHECK (pickup_window_minutes_snapshot > 0);
