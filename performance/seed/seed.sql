INSERT INTO municipality (name)
VALUES ('performance-municipality')
ON CONFLICT (name) DO NOTHING;

INSERT INTO team (municipality_id, name)
SELECT id, 'performance-team'
FROM municipality
WHERE name = 'performance-municipality'
ON CONFLICT (municipality_id, name) DO NOTHING;

INSERT INTO hub (municipality_id, name, latitude, longitude, green_space)
SELECT id, 'performance-hub', 38.7223, -9.1393, TRUE
FROM municipality
WHERE name = 'performance-municipality'
ON CONFLICT (name, municipality_id) DO NOTHING;

INSERT INTO hub (municipality_id, name, latitude, longitude, green_space)
SELECT id, 'performance-hub-east', 38.7238, -9.1358, TRUE
FROM municipality
WHERE name = 'performance-municipality'
ON CONFLICT (name, municipality_id) DO NOTHING;

INSERT INTO vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
SELECT 'Performance E-Bike', 500, 80, 60, id
FROM municipality
WHERE name = 'performance-municipality'
ON CONFLICT (name) DO NOTHING;

INSERT INTO vehicle (
    unique_serial, municipality_id, hub_id, vehicle_type_id,
    status, deleted, active, battery_percent, pending_maintenance
)
SELECT
    'PERF-EB-' || LPAD(unit::text, 3, '0'),
    municipality.id,
    hub.id,
    vehicle_type.id,
    'AVAILABLE',
    FALSE,
    TRUE,
    NULL,
    FALSE
FROM municipality
JOIN hub ON hub.municipality_id = municipality.id AND hub.name = 'performance-hub'
JOIN vehicle_type ON vehicle_type.municipality_id = municipality.id
    AND vehicle_type.name = 'Performance E-Bike'
CROSS JOIN generate_series(1, 100) AS unit
WHERE municipality.name = 'performance-municipality'
ON CONFLICT (unique_serial) DO NOTHING;

INSERT INTO app_user (
    municipality_id, team_id, name, username, password_hash, role, status
)
SELECT
    municipality.id,
    team.id,
    'Performance Worker ' || unit,
    'perf-worker-' || LPAD(unit::text, 2, '0') || '@example.test',
    '$2a$10$gU6RTpjaeEg1bio8UDWj/O3fYWccM.CZ5TwnnRFQtnJwSg0EnJpsS',
    'FIELD_WORKER',
    'ACTIVE'
FROM municipality
JOIN team ON team.municipality_id = municipality.id AND team.name = 'performance-team'
CROSS JOIN generate_series(1, 50) AS unit
WHERE municipality.name = 'performance-municipality'
ON CONFLICT (username) DO NOTHING;

INSERT INTO team_payment_account (municipality_id, team_id)
SELECT municipality.id, team.id
FROM municipality
JOIN team ON team.municipality_id = municipality.id AND team.name = 'performance-team'
WHERE municipality.name = 'performance-municipality'
ON CONFLICT (team_id) DO NOTHING;

INSERT INTO municipal_rule_version (
    municipality_id, version_number, effective_at, max_trip_duration_minutes,
    minimum_battery_percent, pickup_window_minutes, hub_minimum_occupancy,
    hub_maximum_occupancy, deposit_amount, overtime_rate_per_minute, availability_target_percent
)
SELECT id, 1, TIMESTAMP WITH TIME ZONE '1970-01-01 00:00:00+00', 120, 25, 15,
       NULL, NULL, 0, 0, 90
FROM municipality
WHERE name = 'performance-municipality'
ON CONFLICT (municipality_id, version_number) DO NOTHING;
