CREATE VIEW dashboard_trip_intervals AS
SELECT
    trip.id AS trip_id,
    trip.municipality_id,
    trip.origin_hub_id AS hub_id,
    trip.started_at,
    trip.ended_at
FROM trip;

CREATE VIEW dashboard_trips_per_day AS
SELECT
    municipality_id,
    hub_id,
    (started_at AT TIME ZONE 'UTC')::date AS trip_day,
    count(*) AS trip_count
FROM dashboard_trip_intervals
GROUP BY municipality_id, hub_id, (started_at AT TIME ZONE 'UTC')::date;

CREATE VIEW dashboard_closed_ticket_repairs AS
SELECT
    ticket.id AS ticket_id,
    ticket.municipality_id,
    vehicle.hub_id,
    ticket.started_at,
    ticket.closed_at,
    extract(epoch FROM (ticket.closed_at - ticket.started_at)) AS repair_seconds
FROM maintenance_ticket ticket
JOIN vehicle ON vehicle.id = ticket.vehicle_id
WHERE ticket.status = 'CLOSED'
  AND ticket.started_at IS NOT NULL
  AND ticket.closed_at IS NOT NULL
  AND ticket.closed_at >= ticket.started_at;

CREATE VIEW dashboard_vehicle_readiness_intervals AS
WITH state_points AS (
    SELECT vehicle_id, occurred_at AS state_at
    FROM vehicle_status_event
    UNION
    SELECT vehicle_id, occurred_at AS state_at
    FROM availability_event
),
ordered_points AS (
    SELECT
        vehicle_id,
        state_at,
        lead(state_at) OVER (PARTITION BY vehicle_id ORDER BY state_at) AS state_end
    FROM (SELECT DISTINCT vehicle_id, state_at FROM state_points) points
),
vehicle_states AS (
    SELECT
        vehicle.id AS vehicle_id,
        vehicle.municipality_id,
        vehicle.hub_id,
        vehicle.active,
        vehicle.deleted,
        point.state_at,
        point.state_end,
        (
            SELECT event.to_status
            FROM vehicle_status_event event
            WHERE event.vehicle_id = vehicle.id
              AND event.occurred_at <= point.state_at
            ORDER BY event.occurred_at DESC, event.id DESC
            LIMIT 1
        ) AS vehicle_status,
        coalesce((
            SELECT event.to_status
            FROM availability_event event
            WHERE event.vehicle_id = vehicle.id
              AND event.occurred_at <= point.state_at
            ORDER BY event.occurred_at DESC, event.id DESC
            LIMIT 1
        ), 'AVAILABLE') AS availability_status
    FROM ordered_points point
    JOIN vehicle ON vehicle.id = point.vehicle_id
)
SELECT
    vehicle_id,
    municipality_id,
    hub_id,
    active,
    deleted,
    state_at AS ready_from,
    state_end AS ready_to,
    vehicle_status = 'AVAILABLE' AND availability_status = 'AVAILABLE' AS is_ready
FROM vehicle_states
WHERE vehicle_status IS NOT NULL;
