ALTER TABLE maintenance_ticket
    ADD COLUMN description VARCHAR(2000),
    ADD COLUMN reporter_id BIGINT,
    ADD COLUMN photo_key VARCHAR(36),
    ADD COLUMN photo_content_type VARCHAR(40);

ALTER TABLE maintenance_ticket
    DROP CONSTRAINT ck_maintenance_ticket_type,
    ADD CONSTRAINT ck_maintenance_ticket_type CHECK (type IN (
        'motor_overheat', 'battery_failure', 'gps_failure', 'brake_failure', 'lock_failure', 'other'
    )),
    DROP CONSTRAINT ck_maintenance_ticket_source,
    ADD CONSTRAINT ck_maintenance_ticket_source CHECK (source IN ('MANUAL', 'TELEMETRY', 'FIELD_REPORT')),
    ADD CONSTRAINT fk_maintenance_ticket_reporter_municipality
        FOREIGN KEY (reporter_id, municipality_id)
        REFERENCES app_user (id, municipality_id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_maintenance_ticket_photo_metadata CHECK (
        (photo_key IS NULL AND photo_content_type IS NULL)
        OR (photo_key IS NOT NULL AND photo_content_type IS NOT NULL
            AND photo_content_type IN ('image/jpeg', 'image/png', 'image/webp'))
    ),
    ADD CONSTRAINT ck_maintenance_ticket_field_report_details CHECK (
        source <> 'FIELD_REPORT'
        OR (description IS NOT NULL AND btrim(description) <> '' AND reporter_id IS NOT NULL)
    );

CREATE INDEX ix_maintenance_ticket_reporter ON maintenance_ticket (reporter_id);
