INSERT INTO municipality (name)
VALUES ('e2e-municipality')
ON CONFLICT (name) DO NOTHING;

INSERT INTO team (municipality_id, name)
SELECT id, 'E2E Municipal Team'
FROM municipality
WHERE name = 'e2e-municipality'
ON CONFLICT (municipality_id, name) DO NOTHING;

INSERT INTO team_payment_account (municipality_id, team_id)
SELECT municipality.id, team.id
FROM municipality
JOIN team ON team.municipality_id = municipality.id AND team.name = 'E2E Municipal Team'
WHERE municipality.name = 'e2e-municipality'
ON CONFLICT (team_id) DO NOTHING;

INSERT INTO municipal_rule_version (
    municipality_id, version_number, effective_at, max_trip_duration_minutes,
    minimum_battery_percent, pickup_window_minutes, hub_minimum_occupancy,
    hub_maximum_occupancy, deposit_amount, overtime_rate_per_minute,
    availability_target_percent
)
SELECT id, 1, TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00', 120, 25, 15,
       NULL, NULL, 0, 0, 90
FROM municipality
WHERE name = 'e2e-municipality'
ON CONFLICT (municipality_id, version_number) DO NOTHING;

INSERT INTO hub (
    municipality_id, name, latitude, longitude, green_space, min_occupancy, max_occupancy
)
SELECT id, 'E2E Central Hub', 40.6405, -8.6538, TRUE, 1, 4
FROM municipality
WHERE name = 'e2e-municipality'
ON CONFLICT (name, municipality_id) DO NOTHING;

INSERT INTO hub (
    municipality_id, name, latitude, longitude, green_space, min_occupancy, max_occupancy
)
SELECT id, 'E2E Garden Hub', 40.6700, -8.6200, TRUE, 1, 1
FROM municipality
WHERE name = 'e2e-municipality'
ON CONFLICT (name, municipality_id) DO NOTHING;

INSERT INTO vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
SELECT 'E2E Cargo Bike', 500, 80, 60, id
FROM municipality
WHERE name = 'e2e-municipality'
ON CONFLICT (name) DO NOTHING;

INSERT INTO vehicle (
    unique_serial, municipality_id, hub_id, vehicle_type_id,
    status, deleted, active, battery_percent, pending_maintenance
)
SELECT
    seed.serial,
    municipality.id,
    hub.id,
    vehicle_type.id,
    'AVAILABLE',
    FALSE,
    TRUE,
    NULL,
    FALSE
FROM (
    VALUES
        ('E2E-BIKE-01', 'E2E Central Hub'),
        ('E2E-BIKE-02', 'E2E Central Hub'),
        ('E2E-BIKE-03', 'E2E Central Hub'),
        ('E2E-BIKE-04', 'E2E Garden Hub')
) AS seed(serial, hub_name)
JOIN municipality ON municipality.name = 'e2e-municipality'
JOIN hub ON hub.municipality_id = municipality.id AND hub.name = seed.hub_name
JOIN vehicle_type ON vehicle_type.municipality_id = municipality.id
    AND vehicle_type.name = 'E2E Cargo Bike'
ON CONFLICT (unique_serial) DO NOTHING;

INSERT INTO app_user (
    municipality_id, team_id, name, username, password_hash, role, status
)
SELECT
    municipality.id,
    team.id,
    seed.name,
    seed.username,
    '$2a$10$rzvlHZyMX9Ca20xlQ8wJ8uLziWIYH.ldSEM4VAUm8h8t0e6nSJj6W',
    seed.role,
    'ACTIVE'
FROM (
    VALUES
        ('E2E Administrator', 'e2e-admin@example.test', 'MUNICIPAL_ADMINISTRATOR'),
        ('E2E Operator', 'e2e-operator@example.test', 'FLEET_OPERATOR'),
        ('E2E Worker', 'e2e-worker@example.test', 'FIELD_WORKER'),
        ('E2E Technician', 'e2e-tech@example.test', 'FIELD_TECHNICIAN')
) AS seed(name, username, role)
JOIN municipality ON municipality.name = 'e2e-municipality'
JOIN team ON team.municipality_id = municipality.id AND team.name = 'E2E Municipal Team'
ON CONFLICT (username) DO NOTHING;
