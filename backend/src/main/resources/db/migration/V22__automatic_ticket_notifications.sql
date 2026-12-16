ALTER TABLE maintenance_deadline_notification
    DROP CONSTRAINT ck_maintenance_deadline_notification_type,
    ADD CONSTRAINT ck_maintenance_deadline_notification_type CHECK (
        notification_type IN ('APPROACHING', 'OVERDUE', 'TICKET_CREATED')
    );
