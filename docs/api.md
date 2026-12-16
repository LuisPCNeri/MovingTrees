# API reference

Base URL:

- Docker Compose: `http://localhost:8081`
- Backend started directly: `http://localhost:8080`

The generated OpenAPI documentation is available at:

- `/v3/api-docs`
- `/v3/api-docs.yaml`
- `/swagger-ui/index.html`

## Authentication

User, team, vehicle, vehicle-type, and hub endpoints require an authenticated
HTTP session. User and team operations require the session role
`MUNICIPAL_ADMINISTRATOR`. Vehicle, vehicle-type, and hub operations require the
session role `FLEET_OPERATOR`. Reservation creation requires the `FIELD_WORKER`
role and a user identity in the session. The session contains the caller's user
ID, role, team ID, and municipality ID. Reservation creation also verifies the
active user account and obtains the team from that account.

`POST /auth/login` creates the authenticated session. Send the user's credentials
as JSON:

```http
POST /auth/login
Content-Type: application/json

{
  "username": "paulo@example.test",
  "password": "example-password"
}
```

On success, the endpoint returns the user profile and sets a `JSESSIONID` cookie:

```http
HTTP/1.1 200 OK
Set-Cookie: JSESSIONID=<session-id>
Content-Type: application/json
```

```json
{
  "id": 5,
  "name": "Paulo Silva",
  "username": "paulo@example.test",
  "role": "FIELD_WORKER",
  "status": "ACTIVE",
  "municipalityId": 1,
  "teamId": 2
}
```

Invalid or inactive credentials return `401` with the same generic message.
Missing or blank credentials return `400` with field validation errors.

Use the returned session cookie on subsequent requests:
session role `FLEET_OPERATOR`, except `GET /vehicle-types` (also open to
`MUNICIPAL_ADMINISTRATOR`) and `GET /hubs`, which also allow active `FIELD_WORKER` callers (session must include user
identity) scoped to their municipality, and `GET /hubs/{hubId}/vehicles` which
requires an active `FIELD_WORKER`. Reservation creation requires the `FIELD_WORKER`
role and a user identity in the session. Vehicle recommendations also require an
active `FIELD_WORKER` session with a user identity so the caller's team
restrictions can be applied. The municipality and user are read from the
session; the reservation's team is taken from that user's active account.
Send the session cookie:

```http
Cookie: JSESSIONID=<session-id>
```

`POST /auth/logout` invalidates the authenticated HTTP session. It returns
`204 No Content` with no body, and the previous `JSESSIONID` cookie can no longer
access authenticated endpoints. A request without an authenticated session
returns `401` with the standard authentication error.

```http
POST /auth/logout
Cookie: JSESSIONID=<session-id>
```

`GET /auth/me` returns the profile associated with the authenticated session.
It includes the session role, team, and municipality, plus permissions derived
from the capabilities currently implemented for that role.

```http
GET /auth/me
Cookie: JSESSIONID=<session-id>
```

Success (`200 OK`):

```json
{
  "id": 5,
  "name": "Paulo Silva",
  "username": "paulo@example.test",
  "role": "FIELD_WORKER",
  "status": "ACTIVE",
  "municipalityId": 1,
  "teamId": 2,
  "permissions": [
    "VEHICLE_AVAILABILITY",
    "RESERVATION_CREATE",
    "RESERVATION_READ_OWN",
    "VEHICLE_RECOMMENDATIONS"
  ]
}
```

Permissions are role-derived, not a separately configurable policy. Roles
without currently implemented guarded operations return an empty `permissions`
array. A missing or incomplete session returns `401 Unauthorized`:

```json
{
  "message": "Authentication required",
  "fieldErrors": {}
}
```

Every session-authenticated business operation declares the permission it
requires. The method-level authorization layer resolves the caller's role from
the session and rejects a request with `403 Forbidden` and an **empty body** when
the role lacks that permission or the session has no municipality. The empty
body is intentional so a denied request never returns the requested resource.
Domain refusals that happen after authorization (for example, acting on another
user's record in the same municipality) still use the JSON error body documented
below. Sign-in, profile, and the simulator API-key endpoint are not guarded by
this layer.

Municipality isolation is enforced independently of the role check. Repository
queries run with a Hibernate filter bound to the session municipality for every
municipality-scoped entity, so a query cannot return another municipality's rows
even if a service omits an explicit municipality predicate. The filter remains
active for the whole transaction, covering lazy loading and any later ORM query
in the same unit of work, and a request fails instead of running unscoped when
the filter cannot be applied.

For example, blank fields return `400`:

```json
{
  "message": "Validation failed",
  "fieldErrors": {
    "username": "must not be blank",
    "password": "must not be blank"
  }
}
```

Unknown usernames, incorrect passwords, and inactive accounts all return the
same `401` body:

```json
{
  "message": "Invalid credentials",
  "fieldErrors": {}
}
```

The simulator endpoint uses a shared API key instead of a session:

```http
X-Simulator-Api-Key: <SIMULATOR_API_KEY>
```

## Errors

Errors use this response body:

```json
{
  "message": "Validation failed",
  "fieldErrors": {
    "batteryCapacity": "must be greater than 0"
  }
}
```

| Status | Meaning |
| --- | --- |
| `400` | Invalid body, paging, filter, user update, maintenance ticket details, vehicle-type/hub/team assignment, or login credentials |
| `401` | Missing/incomplete session for `/auth/me` or `/auth/logout`, invalid login credentials, or missing/incorrect simulator API key |
| `403` | Caller lacks the required permission or has no municipality (empty body for permission denials), or a domain operation refused the request (JSON body) |
| `404` | Resource or technician not found in the caller's municipality |
| `409` | Duplicate data, conflicting reservation interval, invalid ticket status transition, closed ticket assignment, vehicle type still in use, vehicle actively in use, or a same-hub transfer |
| `422` | Reservation violates a municipal rule |

## Endpoints

| Method | Path | Description | Success |
| --- | --- | --- | --- |
| `POST` | `/auth/login` | Sign in and create an authenticated HTTP session | `200` |
| `POST` | `/auth/logout` | Sign out and invalidate the authenticated HTTP session | `204` |
| `GET` | `/auth/me` | Read the current session's user profile and role-derived permissions | `200` |
| `POST` | `/vehicle-types` | Create a vehicle type | `201` |
| `GET` | `/vehicle-types` | List vehicle types in the caller's municipality (fleet operator, municipal administrator or active field worker; team-restricted types are hidden for field workers) | `200` |
| `PUT` | `/vehicle-types/{id}` | Update a vehicle type | `200` |
| `DELETE` | `/vehicle-types/{id}` | Delete an unused vehicle type | `204` |
| `POST` | `/vehicles` | Register a vehicle | `201` |
| `GET` | `/vehicles` | List the municipality's vehicles | `200` |
| `GET` | `/vehicles/{id}` | Get a vehicle | `200` |
| `GET` | `/vehicles/{id}/status-history` | View a vehicle's status history | `200` |
| `GET` | `/vehicles/{id}/maintenance-history` | View a vehicle's recorded maintenance interventions | `200` |
| `GET` | `/vehicles/{id}/availability` | List booked intervals for a vehicle | `200` |
| `GET` | `/vehicles/{id}/availability-log` | View automatic availability blocks and recoveries for a vehicle | `200` |
| `PUT` | `/vehicles/{id}` | Update a vehicle | `200` |
| `PATCH` | `/vehicles/{id}/activation` | Activate or deactivate a vehicle | `200` |
| `DELETE` | `/vehicles/{id}` | Soft-delete an idle vehicle | `204` |
| `GET` | `/fleet/summary` | Count the municipality's vehicles by status | `200` |
| `POST` | `/hubs` | Register a hub in the caller's municipality | `201` |
| `GET` | `/hubs` | List the caller's hubs with occupancy (fleet operator or active field worker) | `200` |
| `GET` | `/hubs/overview` | View occupancy, limits, and active alerts for the caller's hubs | `200` |
| `GET` | `/hubs/{id}` | Get a hub and its assigned vehicles | `200` |
| `GET` | `/hubs/{hubId}/vehicles` | Browse available vehicles at a hub, optionally filtered by type, minimum load, and minimum autonomy | `200` |
| `PUT` | `/hubs/{id}` | Update a hub | `200` |
| `GET` | `/alerts` | List active and historical occupancy alerts | `200` |
| `POST` | `/vehicles/{id}/transfer` | Transfer an idle vehicle to another hub | `200` |
| `GET` | `/internal/simulator/fleet` | Fleet snapshot for the simulator | `200` |
| `POST` | `/users` | Create a user | `201` |
| `GET` | `/users` | List the municipality's users | `200` |
| `GET` | `/users/{id}` | Get a user | `200` |
| `PUT` | `/users/{id}` | Update a user's role and/or team | `200` |
| `PATCH` | `/users/{id}/status` | Activate or deactivate a user | `200` |
| `GET` | `/teams` | List the municipality's teams | `200` |
| `GET` | `/payments` | List municipal payment movements, optionally filtered by team and period | `200` |
| `GET` | `/payments/{id}` | View a payment movement in the caller's municipality | `200` |
| `GET` | `/municipalities/me/payment-config` | Read municipal deposit and overtime configuration | `200` |
| `PUT` | `/municipalities/me/payment-config` | Update municipal deposit and overtime configuration | `200` |
| `POST` | `/recommendations` | Recommend vehicles at a hub for a load and distance | `200` |
| `POST` | `/reservations` | Create a scheduled reservation | `201` |
| `POST` | `/reservations/immediate` | Start an immediate use reservation | `201` |
| `GET` | `/reservations` | List reservations visible to the caller | `200` |
| `GET` | `/trips` | List the signed-in field worker's active and past trips | `200` |
| `POST` | `/trips` | Start a trip from a valid reservation | `201` |
| `GET` | `/trips/{id}` | View trip details as its owner or a fleet operator | `200` |
| `POST` | `/trips/{id}/end` | End a trip at a hub in the vehicle's municipality | `200` |
| `GET` | `/trips/{id}/charges` | View the deposit, overtime, and total for one of the caller's trips | `200` |
| `GET` | `/reservations/{id}` | View reservation details | `200` |
| `GET` | `/reservations/{id}/history` | View a reservation's status history | `200` |
| `POST` | `/reservations/{id}/cancel` | Cancel a reservation that has not started | `200` |
| `POST` | `/tickets` | Create a maintenance ticket for a vehicle in the operator's municipality | `201` |
| `POST` | `/tickets/reports` | Submit a field problem report with an optional photo | `201` |
| `GET` | `/tickets` | List maintenance tickets in the operator's municipality with optional filters and paging | `200` |
| `GET` | `/tickets/{id}` | View ticket details and its chronological history | `200` |
| `GET` | `/tickets/{id}/photo` | View a ticket photo as an operator or assigned technician | `200` |
| `GET` | `/technicians` | List active technicians in the operator's municipality for assignment | `200` |
| `GET` | `/technician/tickets` | List the signed-in technician's open assigned tickets ordered by urgency and deadline | `200` |
| `GET` | `/tickets/{id}/interventions` | List a ticket's interventions in chronological order | `200` |
| `POST` | `/tickets/{id}/interventions` | Record an inspection, repair, or battery replacement on an assigned ticket | `201` |
| `PATCH` | `/tickets/{id}/assign` | Assign an open ticket to an active technician in the same municipality | `200` |
| `PATCH` | `/tickets/{id}/status` | Advance a ticket to the next status in the repair workflow | `200` |
| `GET` | `/notifications` | List the current user's in-app notifications with optional unread filter and paging | `200` |
| `PATCH` | `/notifications/{id}/read` | Mark one of the current user's notifications as read | `204` |
| `GET` | `/notifications/maintenance` | List the current fleet operator's in-app maintenance deadline notifications | `200` |

## Hubs

Hub operations require the `FLEET_OPERATOR` session role. The municipality is
always taken from the session; a municipality identifier in a request body is
not accepted as a way to select the hub's municipality. Hubs are ordered by
name. `occupancy` is calculated from vehicle assignments and is not stored;
soft-deleted vehicles are excluded.

### Register a hub

`POST /hubs` creates a hub in the caller's municipality.

Request body:

| Field | Type | Validation |
| --- | --- | --- |
| `name` | string | Required, not blank, at most 100 characters; unique within the municipality |
| `latitude` | number | Required; from `-90` to `90`, inclusive |
| `longitude` | number | Required; from `-180` to `180`, inclusive |
| `greenSpace` | boolean | Required |

```json
{
  "name": "Central Hub",
  "latitude": 38.7223,
  "longitude": -9.1393,
  "greenSpace": true
}
```

Success (`201 Created`):

```json
{
  "id": 1,
  "name": "Central Hub",
  "latitude": 38.7223,
  "longitude": -9.1393,
  "greenSpace": true,
  "municipality": "Lisbon",
  "occupancy": 0
}
```

Responses: `201` created; `400` invalid or missing fields; `403` caller is not
a fleet operator or has no municipality; `409` name already exists in the
caller's municipality.

### List hubs

`GET /hubs` returns all hubs in the caller's municipality with current
occupancy. It requires the session cookie and a `FLEET_OPERATOR` or active
`FIELD_WORKER` role (field worker requests must include user identity). The
municipality is taken from the session.

Request:

```http
GET /hubs
Cookie: JSESSIONID=<session-id>
```

Success (`200 OK`):

```json
[
  {
    "id": 1,
    "name": "Central Hub",
    "latitude": 38.7223,
    "longitude": -9.1393,
    "greenSpace": true,
    "municipality": "Lisbon",
    "occupancy": 5
  }
]
```

No hubs returns `200 OK` with `[]`. Responses: `200` success; `403` caller is
not a fleet operator/active field worker, or has no municipality/user identity.

### Hub occupancy overview

`GET /hubs/overview` returns the caller municipality's hubs with their current
occupancy, configured occupancy range, and active occupancy alert. Hubs are
ordered by name. `minOccupancy` and `maxOccupancy` are `null` when the
corresponding limit is not configured. `activeAlert` is `null` when the hub has
no active alert.

Request:

```http
GET /hubs/overview
Cookie: JSESSIONID=<session-id>
```

Success (`200 OK`):

```json
[
  {
    "id": 1,
    "name": "Central Hub",
    "municipality": "Lisbon",
    "occupancy": 1,
    "minOccupancy": 2,
    "maxOccupancy": 5,
    "activeAlert": {
      "id": 3,
      "limitType": "MINIMUM",
      "raisedAt": "2026-01-02T03:04:05Z"
    }
  }
]
```

When no active alert exists, `activeAlert` is `null`. No hubs returns
`200 OK` with `[]`. Responses: `200` success; `403` caller is not a fleet
operator or has no municipality.

### View hub details

`GET /hubs/{id}` returns the hub and vehicles assigned to it. The hub must
belong to the caller's municipality; a foreign hub is returned as `404`.

Request:

```http
GET /hubs/1
Cookie: JSESSIONID=<session-id>
```

Success (`200 OK`):

```json
{
  "id": 1,
  "name": "Central Hub",
  "latitude": 38.7223,
  "longitude": -9.1393,
  "greenSpace": true,
  "municipality": "Lisbon",
  "occupancy": 1,
  "vehicles": [
    {
      "id": 10,
      "uniqueSerial": "MT-EB-01",
      "status": "AVAILABLE",
      "hub": {
        "id": 1,
        "name": "Central Hub"
      },
      "type": {
        "id": 1,
        "name": "E-Scooter",
        "batteryCapacity": 500,
        "maxLoad": 40,
        "autonomy": 30
      },
      "municipality": {
        "id": 1,
        "name": "Lisbon"
      }
    }
  ]
}
```

The response vehicle objects use the existing vehicle response schema.
Responses: `200` success; `403` caller is not a fleet operator or has no
municipality; `404` hub does not exist in the caller's municipality.

### Browse available vehicles at a hub

`GET /hubs/{hubId}/vehicles` returns the bookable vehicles currently assigned
to a hub in the caller's municipality. It requires an active `FIELD_WORKER`
session that includes the caller's user identity, so team restrictions can be
applied. The municipality and user are read from the session.

Only vehicles that are active, not soft-deleted, have status `AVAILABLE`, are
not pending maintenance, have no active telemetry fault, and whose battery is
at or above the municipality's minimum reservation battery are returned.
Vehicle types restricted for the caller's team are excluded. Results are ordered by `uniqueSerial`.

Optional query parameters:
- `typeId` narrows the result to one vehicle type in the caller's municipality.
- `minLoad` keeps only vehicles whose type maximum load is greater than or equal to the value.
- `minAutonomy` keeps only vehicles whose type autonomy is greater than or equal to the value.

When provided, `minLoad` and `minAutonomy` are applied together with `typeId`
and the normal availability rules. `minLoad` and `minAutonomy` must be
non-negative integers; negative values return `400`. An unknown or foreign
`typeId` returns `400`. When the requested type is restricted for the caller's
team, the response is an empty list. When no vehicle matches, the response is
also an empty list.

Request:

```http
GET /hubs/1/vehicles?typeId=2&minLoad=50&minAutonomy=30
Cookie: JSESSIONID=<session-id>
```

Success (`200 OK`):

```json
[
  {
    "id": 10,
    "uniqueSerial": "MT-CB-01",
    "status": "AVAILABLE",
    "available": true,
    "batteryPercent": 60.0,
    "hub": {
      "id": 1,
      "name": "Parque Central"
    },
    "type": {
      "id": 2,
      "name": "Cargo Bike",
      "batteryCapacity": 750,
      "maxLoad": 60,
      "autonomy": 48
    }
  }
]
```

Responses: `200` success or empty list; `400` invalid, malformed, or foreign
`typeId`, or negative/non-numeric `minLoad`/`minAutonomy`; `403` caller is not an
active field worker or has no municipality or user identity; `404` hub does not
exist in the caller's municipality.

### Edit a hub

`PUT /hubs/{id}` replaces the hub's editable fields. It uses the same body and
validation rules as hub registration. Municipality cannot be changed and
vehicles assigned to the hub remain assigned.

Request:

```http
PUT /hubs/1
Content-Type: application/json
Cookie: JSESSIONID=<session-id>
```

```json
{
  "name": "Updated Central Hub",
  "latitude": 38.7223,
  "longitude": -9.1393,
  "greenSpace": false
}
```

Success (`200 OK`) returns the updated hub response shown for registration,
including the current `occupancy`.

Responses: `200` success; `400` invalid or missing fields; `403` caller is not
a fleet operator or has no municipality; `404` hub does not exist in the
caller's municipality; `409` name already exists in the caller's municipality.

## Vehicle recommendations

`POST /recommendations` returns the vehicles at a hub that can carry a required
load over a required distance, ranked by suitability. It requires an active
`FIELD_WORKER` session that includes the caller's user identity, so the caller's
municipality and team restrictions can be applied. The hub must belong to the
caller's municipality.

Request body:

| Field | Type | Validation |
| --- | --- | --- |
| `hubId` | integer | Required, positive; hub must exist in the caller's municipality |
| `loadKg` | integer | Required, positive; total load in kilograms |
| `distanceKm` | integer | Required, positive; estimated travel distance in kilometres |

```json
{
  "hubId": 1,
  "loadKg": 50,
  "distanceKm": 12
}
```

Only bookable vehicles at the hub are considered: active, not soft-deleted,
status `AVAILABLE`, not pending maintenance, without an active telemetry fault,
with a battery level at or above the municipality's minimum reservation battery
and with a vehicle type that is
not restricted for the caller's team. A bookable vehicle is suggested when its
type `maxLoad` is greater than or equal to `loadKg` and its type `autonomy` is
greater than or equal to `distanceKm` (both expressed in the request units,
kg and km).

Suggestions are ranked by suitability, best first:

1. smallest `maxLoadKg` that still satisfies the load;
2. smallest `autonomyKm` that still satisfies the distance;
3. highest `batteryPercent`;
4. `uniqueSerial` ascending, then vehicle `id` ascending, for stable ties.

Each suggestion includes the vehicle's maximum load and autonomy plus its
current battery level:

```json
{
  "hubId": 1,
  "requiredLoadKg": 50,
  "requiredDistanceKm": 12,
  "vehicles": [
    {
      "id": 10,
      "uniqueSerial": "MT-CB-01",
      "type": "Cargo Bike",
      "batteryPercent": 60.0,
      "maxLoadKg": 60,
      "autonomyKm": 48
    }
  ],
  "unmet": [],
  "message": null
}
```

When no available vehicle satisfies the request, the response is still
`200 OK` with an explicit payload. `unmet` lists the requirements no available
vehicle meets (`loadKg`, `distanceKm`, or both) and `message` explains the
failure. `message` is `null` when there are suggestions.

```json
{
  "hubId": 1,
  "requiredLoadKg": 120,
  "requiredDistanceKm": 12,
  "vehicles": [],
  "unmet": ["loadKg"],
  "message": "No available vehicle can carry 120 kg."
}
```

A request that no single vehicle satisfies while each requirement is met by a
different vehicle returns `vehicles: []`, an empty `unmet` array, and
`"message": "No available vehicle meets all the requirements."`.

Responses: `200` success or an explicit no-suitable-vehicle payload; `400`
invalid body or non-positive `hubId`, `loadKg`, or `distanceKm`; `403` caller is
not an active field worker or has no municipality or user identity; `404` hub
does not exist in the caller's municipality.

## Occupancy alerts

Occupancy alerts require the `FLEET_OPERATOR` session role. The municipality is
taken from the session, so the response only contains alerts for hubs in the
caller's municipality.

### List occupancy alerts

`GET /alerts` returns active and historical alerts. Historical alerts are
retained after they are cleared. The response is paged and ordered by
`raisedAt` descending, then by alert `id` descending.

| Query parameter | Description |
| --- | --- |
| `hubId` | Filter by hub in the caller's municipality |
| `type` | One of `MINIMUM`, `MAXIMUM` |
| `active` | `true` for active alerts, `false` for cleared alerts; omit for both |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

Request:

```http
GET /alerts?hubId=1&type=MINIMUM&active=true&page=0&size=20
Cookie: JSESSIONID=<session-id>
```

Success (`200 OK`):

```json
{
  "content": [
    {
      "id": 7,
      "hub": {
        "id": 1,
        "name": "Central Hub"
      },
      "limitType": "MINIMUM",
      "active": true,
      "raisedAt": "2026-01-02T03:04:05Z",
      "clearedAt": null
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

`active` is `true` while `clearedAt` is `null`. Cleared alerts remain in the
response when the `active` filter is omitted or set to `false`. No matching
alerts returns `200 OK` with an empty `content` array. Responses: `200` success;
`400` invalid paging or a `hubId` outside the caller's municipality; `403`
caller is not a fleet operator or has no municipality.

## Vehicle types

`GET /vehicle-types` is available to `FLEET_OPERATOR`, `MUNICIPAL_ADMINISTRATOR`
(to set team restrictions in the municipal rules) and active `FIELD_WORKER`
callers from the same municipality. For field workers, vehicle types restricted
for the caller's team are omitted. Write operations (`POST/PUT/DELETE`) remain
restricted to `FLEET_OPERATOR`.

Vehicle type request body:

```json
{
  "name": "E-Scooter",
  "batteryCapacity": 500,
  "maxLoad": 40,
  "autonomy": 30
}
```

`name` is required, limited to 255 characters, and must be unique. `batteryCapacity`,
`maxLoad`, and `autonomy` are required positive integers; zero and negative
values are rejected. Values are expressed in these units:

| Field | Unit |
| --- | --- |
| `batteryCapacity` | Wh (watt-hours) |
| `maxLoad` | kg (kilograms) |
| `autonomy` | km (kilometres) |

A duplicate `name` returns `409` with `fieldErrors.name` set to `must be unique`.

Vehicle type response:

```json
{
  "id": 1,
  "name": "E-Scooter",
  "batteryCapacity": 500,
  "maxLoad": 40,
  "autonomy": 30,
  "municipalityId": 1
}
```

`DELETE /vehicle-types/{id}` returns `409` with the message
`Vehicle type is in use and cannot be deleted` while any vehicle still
references the type.

## Vehicles

### Register a vehicle

```json
{
  "uniqueSerial": "MT-EB-01",
  "vehicleTypeId": 1,
  "hubId": 1
}
```

`uniqueSerial` is required, limited to 100 characters, and must be globally
unique. The vehicle type and hub must belong to the caller's municipality.
New vehicles start with status `AVAILABLE` and `active: true`.

Vehicle response:

```json
{
  "id": 1,
  "uniqueSerial": "MT-EB-01",
  "status": "AVAILABLE",
  "active": true,
  "hub": {
    "id": 1,
    "name": "central-hub"
  },
  "type": {
    "id": 1,
    "name": "E-Scooter",
    "batteryCapacity": 500,
    "maxLoad": 40,
    "autonomy": 30
  },
  "municipality": {
    "id": 1,
    "name": "demo-municipality"
  },
  "unavailableReasons": []
}
```

The `hub.name` field contains the hub code.

`unavailableReasons` lists what currently blocks the vehicle from being booked,
in this order: `OPEN_MAINTENANCE_TICKET`, `INSUFFICIENT_BATTERY` (latest battery
below the municipality minimum, or no reading yet), `ACTIVE_FAULT`. An empty list
means nothing blocks it. Every vehicle response from `/vehicles` and the
vehicles in `GET /hubs/{id}` include it.

### List vehicles

`GET /vehicles` returns only vehicles from the caller's municipality.

| Query parameter | Description |
| --- | --- |
| `status` | One of `AVAILABLE`, `RESERVED`, `IN_USE`, `MAINTENANCE`, `OUT_OF_SERVICE` |
| `hubId` | Filter by hub |
| `typeId` | Filter by vehicle type |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

### Update a vehicle

`PUT /vehicles/{id}` uses the same fields as registration plus `status`:

```json
{
  "uniqueSerial": "MT-EB-01",
  "vehicleTypeId": 1,
  "hubId": 1,
  "status": "MAINTENANCE"
}
```

The duplicate-serial check excludes the vehicle being updated. A vehicle with
status `RESERVED` or `IN_USE`, or with a confirmed reservation whose end is still
in the future, cannot be updated. If the update changes the vehicle's hub,
occupancy and occupancy alerts are recalculated for both the source and
destination hubs.

### Activate or deactivate a vehicle

`PATCH /vehicles/{id}/activation` toggles the vehicle's administrative
activation flag without changing its lifecycle `status`:

```json
{
  "active": false
}
```

The request requires `active` and the caller must be a fleet operator for the
vehicle's municipality. The response is the updated vehicle.

Deactivating keeps the current lifecycle status and is allowed for every status
except `IN_USE`. Reservations that already exist are not cancelled by this
operation. Deactivated vehicles remain visible in `GET /vehicles`, but they are
excluded from bookable listings. Reactivating a vehicle is rejected with `409`
while any blocker remains: an open maintenance ticket, insufficient battery, or
an active fault. When no blocker exists, the vehicle is activated and becomes
bookable if its lifecycle status is `AVAILABLE`.

### View a vehicle's status history

`GET /vehicles/{id}/status-history` returns the vehicle's lifecycle status
changes in chronological order. Activation and deactivation are administrative
flags and do not appear in this history.

| Query parameter | Description |
| --- | --- |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

Events are ordered by `occurredAt` ascending and then by event `id` ascending,
so events created at the same timestamp keep a stable order across pages. The
initial event has `fromStatus: null`.

```json
{
  "content": [
    {
      "id": 1,
      "fromStatus": null,
      "toStatus": "AVAILABLE",
      "reason": "Vehicle registered",
      "occurredAt": "2026-01-01T08:00:00Z"
    },
    {
      "id": 2,
      "fromStatus": "AVAILABLE",
      "toStatus": "RESERVED",
      "reason": "Reserved",
      "occurredAt": "2026-01-01T09:00:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 2,
  "totalPages": 1
}
```

The vehicle must belong to the caller's municipality. Unknown vehicles and
vehicles from another municipality return `404`. Unlike `GET /vehicles/{id}`,
this endpoint also returns history for soft-deleted vehicles so their past
status changes remain auditable.

### View a vehicle's maintenance history

`GET /vehicles/{id}/maintenance-history` returns the interventions recorded on
the vehicle's maintenance tickets in chronological order. It is available to the
signed-in fleet operator and accepts the same `page` and `size` parameters and
validation rules as the status-history endpoint.

Each entry includes the ticket ID, vehicle ID, intervention type, notes, the
technician who performed it, and the recorded timestamp. Unknown vehicles and
vehicles from another municipality return `404`.

### Transfer a vehicle

`POST /vehicles/{id}/transfer` moves an idle vehicle to another hub in the
caller's municipality. Transfers are atomic; hub occupancy is derived from the
vehicle's current `hubId` assignment.

Request headers:

```http
Content-Type: application/json
Cookie: JSESSIONID=<session-id>
```

Request body:

| Field | Type | Validation |
| --- | --- | --- |
| `targetHubId` | integer | Required, positive; hub must exist in the caller's municipality |

```json
{
  "targetHubId": 2
}
```

Success (`200 OK`) returns the vehicle response with the new hub:

```json
{
  "id": 10,
  "uniqueSerial": "MT-EB-01",
  "status": "AVAILABLE",
  "active": true,
  "hub": {
    "id": 2,
    "name": "Botanical Hub"
  },
  "type": {
    "id": 1,
    "name": "E-Scooter",
    "batteryCapacity": 500,
    "maxLoad": 40,
    "autonomy": 30
  },
  "municipality": {
    "id": 1,
    "name": "Lisbon"
  }
}
```

Responses: `200` success; `400` missing or invalid `targetHubId`; `403` caller
is not a fleet operator or has no municipality; `404` vehicle or target hub is
not found in the caller's municipality; `409` vehicle is reserved/in use, has a
confirmed reservation that has not ended, is already assigned to the target
hub, or the transfer cannot be persisted.

### Check a vehicle's availability

`GET /vehicles/{id}/availability` returns the vehicle's booked intervals for a
requested `[from, to)` UTC range, used by the reservation period picker. It
requires a `FIELD_WORKER` session in the vehicle's municipality.

| Query parameter | Description |
| --- | --- |
| `from` | Required ISO-8601 instant marking the inclusive range start |
| `to` | Required ISO-8601 instant marking the exclusive range end (`from < to`) |

Only active reservations (`CONFIRMED` and `IN_PROGRESS`) are included;
`CANCELLED`, `EXPIRED`, and `COMPLETED` reservations are excluded. Intervals are
clipped to `[from, to)`, sorted chronologically, and adjacent or overlapping
booked periods are merged. Soft-deleted or foreign-municipality vehicles return
`404`.

```json
{
  "vehicleId": 10,
  "from": "2030-01-01T09:00:00Z",
  "to": "2030-01-01T17:00:00Z",
  "bookedIntervals": [
    {
      "startAt": "2030-01-01T10:00:00Z",
      "endAt": "2030-01-01T12:00:00Z"
    }
  ]
}
```

### View a vehicle's availability log

`GET /vehicles/{id}/availability-log` returns the automatic availability
blocks and recoveries recorded for a vehicle in chronological order. It requires
a `FLEET_OPERATOR` session for the vehicle's municipality.

| Query parameter | Description |
| --- | --- |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

Entries are ordered by `occurredAt` ascending and then by event `id` ascending,
so events recorded at the same timestamp keep a stable order across pages.
Automatic blocks include the reason, such as insufficient battery, an active
fault, or an open maintenance ticket. Recovery entries have `toStatus` set to
`AVAILABLE`.

```json
{
  "content": [
    {
      "id": 1,
      "fromStatus": "AVAILABLE",
      "toStatus": "UNAVAILABLE",
      "reason": "Vehicle unavailable: insufficient battery",
      "occurredAt": "2026-01-01T08:00:00Z"
    },
    {
      "id": 2,
      "fromStatus": "UNAVAILABLE",
      "toStatus": "AVAILABLE",
      "reason": "Telemetry BATTERY",
      "occurredAt": "2026-01-01T09:00:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 2,
  "totalPages": 1
}
```

Unknown vehicles and vehicles from another municipality return `404`. The log
remains available for soft-deleted vehicles.

### Delete a vehicle

`DELETE /vehicles/{id}` sets `deleted = true` without removing the row or its
foreign keys. Soft-deleted vehicles are excluded from vehicle inventory,
hub occupancy, and detail lookups, but remain available through
`GET /vehicles/{id}/status-history`. Deleting a vehicle recalculates occupancy
and occupancy alerts for its hub. A vehicle with status `RESERVED` or `IN_USE`,
or a confirmed reservation that has not ended, cannot be deleted.

## Reservations

`POST /reservations` creates a reservation for an existing vehicle in the
caller's municipality. It requires a `FIELD_WORKER` session with a user ID.
`userId`, `teamId`, and `municipalityId` are not accepted in the request body:
they are derived from the session and the active user record.

Request:

```http
POST /reservations
Content-Type: application/json
Cookie: JSESSIONID=<session-id>
```

```json
{
  "vehicleId": 10,
  "startAt": "2026-12-10T10:00:00Z",
  "endAt": "2026-12-10T11:00:00Z"
}
```

`vehicleId` must be positive. `startAt` and `endAt` are required ISO-8601
instants, and the start must precede the end. Adjacent half-open intervals are
allowed; overlapping reservations for the same vehicle return `409`.

The initial municipal defaults are a maximum duration of 120 minutes, minimum
battery of 25%, and a 15-minute pickup window. The reservation stores a snapshot
of these values. Deactivated vehicles, vehicles in `MAINTENANCE`, low-battery
vehicles, vehicles with an active telemetry fault or another pending availability
block, vehicle types restricted for the user's team, and periods exceeding the
configured maximum return `422` with the violated rule in `fieldErrors.reason`.
Battery eligibility uses the latest `battery_level` received from the simulator
over MQTT, not the vehicle's configured battery capacity. A vehicle without a
simulator battery reading cannot be reserved.

Success (`201 Created`) returns:

```json
{
  "id": 42,
  "status": "CONFIRMED",
  "vehicleId": 10,
  "userId": 5,
  "teamId": 2,
  "vehicleName": "Cargo Bike",
  "vehicleCode": "MT-CB-01",
  "hubName": "Central Hub",
  "startAt": "2026-12-10T10:00:00Z",
  "endAt": "2026-12-10T11:00:00Z",
  "pickupDeadline": "2026-12-10T10:15:00Z",
  "maxDurationMinutesSnapshot": 120,
  "minBatteryPercentSnapshot": 25,
  "pickupWindowMinutesSnapshot": 15,
  "createdAt": "2026-12-03T12:00:00Z"
}
```

A future reservation leaves the vehicle's lifecycle status unchanged until its
window starts. The scheduled lifecycle job changes it to `RESERVED` at the start
and back to `AVAILABLE` at the end.

### Start an immediate use

`POST /reservations/immediate` creates a reservation starting at the server's
current UTC time for the requested `durationMinutes` and immediately transitions
the vehicle status to `RESERVED`. It enforces the same `FIELD_WORKER` role,
municipality scope, validation rules (`422`), and overlap checks (`409`, including
conflicts with existing future reservations) as `POST /reservations`.

```http
POST /reservations/immediate
Content-Type: application/json
Cookie: JSESSIONID=<session-id>
```

```json
{
  "vehicleId": 10,
  "durationMinutes": 45
}
```

`vehicleId` and `durationMinutes` must both be positive. Returns `201 Created`
with the same `ReservationResponse` body.

### List my reservations

`GET /reservations` returns a paginated list (`PagedResponse<ReservationResponse>`)
of the reservations visible to the caller, ordered by `startAt` descending.
A `FIELD_WORKER` sees only their own reservations, while a `FLEET_OPERATOR`
sees every reservation in their municipality. Reservations from other
municipalities are never returned.

Supported query parameters:

| Query parameter | Description |
| --- | --- |
| `status` | Optional status filter: `CONFIRMED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`, or `EXPIRED` |
| `from` | Optional start of the period filter (`[from, to)`, UTC ISO-8601); matches reservations whose `endAt` is after it |
| `to` | Optional end of the period filter (`[from, to)`, UTC ISO-8601); matches reservations whose `startAt` is before it |
| `page` | Page number, default `0` |
| `size` | Page size, default `20`, max `100` |

Both period bounds are optional and may be supplied on their own; when both are
present, `from` must be before `to`, otherwise the request returns `400`. The
period filter uses overlap semantics, so a reservation that starts before
`from` but ends after it is still included. Unauthorized roles return `403`.

```http
GET /reservations?status=CONFIRMED&from=2030-01-01T08:00:00Z&to=2030-01-02T08:00:00Z&page=0&size=20
```

### List my trips

`GET /trips` returns a paginated `PagedResponse<TripResponse>` containing only
the signed-in field worker's trips. `IN_PROGRESS` reservations are exposed as
`ACTIVE` trips and `COMPLETED` reservations as `PAST` trips; other reservation
statuses are excluded. Results are ordered by `startAt` descending, then `id`
descending.

Supported query parameters:

| Query parameter | Description |
| --- | --- |
| `status` | Optional trip status: `ACTIVE` or `PAST`; omitted returns both |
| `from` | Optional start of the period filter (`[from, to)`, UTC ISO-8601); matches trips whose `endAt` is after it |
| `to` | Optional end of the period filter (`[from, to)`, UTC ISO-8601); matches trips whose `startAt` is before it |
| `hubId` | Optional positive hub identifier; matches the trip's displayed hub (origin while active, destination after completion) |
| `page` | Page number, default `0` |
| `size` | Page size, default `20`, max `100` |

Each period bound can be supplied independently. If both are supplied,
`from` must be before `to`; malformed dates, a reversed period, invalid status,
non-positive `hubId`, and invalid paging values return `400`. A hub from another
municipality simply produces no matching trips. The endpoint requires a
`FIELD_WORKER` session; caller identity is taken from that session, and trips
belonging to other users are never returned. Charge amounts are returned when
available from the trip record.

### Start, view, and end a trip

`POST /trips` accepts `{"reservationId": 42}` from the active field worker. The
reservation must belong to the caller, be confirmed, be within its reserved
time window, and have a vehicle in `RESERVED` status. The reservation and
vehicle are advanced to `IN_PROGRESS` and `IN_USE`, and a trip is created in
the same transaction.

`GET /trips/{id}` is visible to the trip's field-worker owner and fleet
operators in the same municipality. Other field workers receive `403`; trips
outside the caller's municipality return `404`. An active trip has a null
`endedAt`.

`POST /trips/{id}/end` accepts `{"hubId": 4}`. The destination must be in the
vehicle's municipality. Distance is the sum of Haversine distances between
consecutive GPS telemetry samples within the trip interval, or zero when fewer
than two samples exist. The trip and reservation are completed, the vehicle is
assigned to the destination hub, and occupancy alerts are recalculated. An open
maintenance ticket leaves the vehicle in maintenance; otherwise it becomes
available. Payment processing is invoked through a no-op adapter pending the
payment story.

```http
GET /trips?status=PAST&from=2030-01-01T08:00:00Z&to=2030-01-08T08:00:00Z&hubId=4&page=0&size=20
Cookie: JSESSIONID=<session-id>
```

Example response:

```json
{
  "content": [
    {
      "id": 42,
      "status": "PAST",
      "vehicleId": 10,
      "vehicleName": "Cargo Bike",
      "vehicleCode": "MT-CB-01",
      "hubId": 4,
      "hubName": "Parque Central",
      "startAt": "2030-01-05T10:00:00Z",
      "endAt": "2030-01-05T11:00:00Z",
      "depositCharge": 12.5,
      "overtimeCharge": 7.25,
      "totalCharge": 19.75
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

### View trip charges

`GET /trips/{id}/charges` returns the charge amounts recorded for one of the
signed-in field worker's `IN_PROGRESS` or `COMPLETED` trips. The response keeps
the deposit and overtime separate and calculates `total` as their sum. Trips
without recorded charges return zero for both charge fields and the total.

```http
GET /trips/42/charges
Cookie: JSESSIONID=<session-id>
```

```json
{
  "tripId": 42,
  "deposit": 12.5,
  "overtime": 7.25,
  "total": 19.75
}
```

Returns `403` if the caller is not a field worker or the trip belongs to another
worker. Returns `404` if no trip with that ID exists in the caller's
municipality or the reservation has not started a trip.

### View reservation details

`GET /reservations/{id}` returns the `ReservationResponse` for a reservation in
the caller's municipality. It is visible to the `FIELD_WORKER` who owns the
reservation and to `FLEET_OPERATOR` callers in the same municipality. Requests
from another field worker, unauthorized roles, or unauthenticated callers return
`403`; missing or foreign-municipality reservations return `404`.

### View a reservation's history

`GET /reservations/{id}/history` returns the reservation's status history as a
paginated `PagedResponse<ReservationStatusHistoryResponse>`, ordered by
`occurredAt` ascending with insertion order as the tie-breaker. Each entry
contains the event `id`, the resulting `status`, and its `occurredAt` timestamp,
so the final entry reflects the reservation's final status (`CANCELLED`,
`EXPIRED`, `COMPLETED`, and so on).

The history is visible to the owning `FIELD_WORKER` and to `FLEET_OPERATOR`
callers in the same municipality. Another field worker or an unauthorized role
receives `403`; a missing or foreign-municipality reservation returns `404`.

Supports `page` (default `0`) and `size` (default `20`, max `100`) query
parameters.

```http
GET /reservations/42/history?page=0&size=20
Cookie: JSESSIONID=<session-id>
```

### Cancel a reservation

`POST /reservations/{id}/cancel` cancels a reservation that has not started a
trip. It requires an active `FIELD_WORKER` session and the reservation must
belong to that worker. The request has no body.

```http
POST /reservations/42/cancel
Cookie: JSESSIONID=<session-id>
```

A `CONFIRMED` reservation is marked `CANCELLED`, a `CANCELLED` event with its
timestamp is appended to the reservation history, and the vehicle returns to
`AVAILABLE` when it is still `RESERVED` by this reservation and no other active
reservation or vehicle state blocks it. Vehicles in `MAINTENANCE`,
`OUT_OF_SERVICE`, or `IN_USE` keep their current status.

Success (`200 OK`) returns the updated `ReservationResponse` with
`status: "CANCELLED"`.

Errors:
- `403` when the caller is not an active field worker who owns the reservation.
- `404` when the reservation does not exist or belongs to another municipality.
- `409` when the reservation has already started a trip or is no longer
  cancellable (for example `IN_PROGRESS`, `COMPLETED`, `CANCELLED`, or
  `EXPIRED`).

### Reservation expiry

A background lifecycle job expires reservations that were not collected within
their configured pickup window. It runs periodically (every 60 seconds by
default, configurable with `reservation.scheduler.fixed-delay-ms`); there is no
HTTP endpoint for expiry.

For each `CONFIRMED` reservation whose pickup deadline
(`startAt + pickupWindowMinutesSnapshot`) has passed, the job:

1. Marks the reservation `EXPIRED`.
2. Appends an `EXPIRED` event with its timestamp to the reservation history.
3. Releases the vehicle to `AVAILABLE` when it is `RESERVED` and no other active
   reservation or vehicle state blocks it.

Reservations whose trip has already started (`IN_PROGRESS`) are never expired,
and vehicles in `MAINTENANCE`, `OUT_OF_SERVICE`, or `IN_USE` keep their current
status.

## Fleet summary

`GET /fleet/summary` returns the caller municipality's vehicle counts grouped by
lifecycle status.

| Query parameter | Description |
| --- | --- |
| `hubId` | Optional hub filter; the hub must belong to the caller's municipality |
| `status` | Optional status filter; one of `AVAILABLE`, `RESERVED`, `IN_USE`, `MAINTENANCE`, `OUT_OF_SERVICE` |
| `active` | Optional activation filter: `true` counts only active vehicles, `false` only deactivated vehicles; omitted includes both |

The response always contains all five statuses in enum order. Missing statuses
have `count: 0`. When `status` is supplied, the other statuses are returned with
`count: 0` instead of being omitted.

```json
{
  "counts": [
    {
      "status": "AVAILABLE",
      "count": 3
    },
    {
      "status": "RESERVED",
      "count": 1
    },
    {
      "status": "IN_USE",
      "count": 0
    },
    {
      "status": "MAINTENANCE",
      "count": 2
    },
    {
      "status": "OUT_OF_SERVICE",
      "count": 0
    }
  ]
}
```

Soft-deleted vehicles are always excluded. Without `active`, deactivated
vehicles are included because the endpoint reports inventory by lifecycle
status. Use `active=true` for the administratively active fleet, or
`active=false` for deactivated vehicles.

The `active` filter only reflects the vehicle activation flag; it does not by
itself mean a vehicle is bookable. Other constraints such as maintenance,
battery and faults are handled separately. An unknown `hubId` or a hub from
another municipality returns `400` with a `fieldErrors.hubId` entry.

## Simulator fleet

`GET /internal/simulator/fleet` returns the fleet and hub coordinates used by
the telemetry simulator.

To publish one requested fault for a registered vehicle and exit, run from the
repository root:

```sh
python -m simulator --inject-fault MT-EB-07 motor_overheat critical
```

The command validates the fault type and severity against the shared telemetry
schema and requires the simulator's normal registry and MQTT environment
settings. It does not change the random fault behavior of a normal simulator
run.

```json
{
  "vehicles": [
    {
      "serial": "MT-EB-01",
      "municipality": "demo-municipality",
      "hub": "central-hub",
      "batteryCapacityWh": 500
    }
  ],
  "hubs": [
    {
      "municipality": "demo-municipality",
      "hub": "central-hub",
      "latitude": 38.7223,
      "longitude": -9.1393
    }
  ]
}
```

## Users

All user endpoints require the session role `MUNICIPAL_ADMINISTRATOR` and only
operate on users from the caller's municipality.

Available roles: `MUNICIPAL_ADMINISTRATOR`, `FIELD_WORKER`, `FLEET_OPERATOR`,
`FIELD_TECHNICIAN`, `CLIENT_MANAGER`, `PLATFORM_ADMIN`.

Available statuses: `INACTIVE`, `ACTIVE`.

### Create a user

```json
{
  "name": "Ana Silva",
  "username": "ana.silva",
  "password": "password123",
  "role": "FIELD_WORKER",
  "teamId": 1
}
```

`name` and `username` are required, limited to 255 characters, and `username`
must be unique. `password` is required, limited to 72 characters, and is stored
hashed. `role` and `teamId` are required. The team must belong to the caller's
municipality. The caller's municipality is taken from the session; any
`municipalityId` sent in the body is ignored. New users start with status
`INACTIVE`. The response includes a `Location` header pointing to
`/users/{id}`.

User response:

```json
{
  "id": 1,
  "name": "Ana Silva",
  "username": "ana.silva",
  "role": "FIELD_WORKER",
  "status": "INACTIVE",
  "municipalityId": 1,
  "teamId": 1
}
```

A duplicate `username` returns `409`. A team from another municipality returns
`400`.

### List users

`GET /users` returns only users from the caller's municipality.

| Query parameter | Description |
| --- | --- |
| `role` | Filter by role |
| `teamId` | Filter by team |
| `status` | One of `INACTIVE`, `ACTIVE` |
| `name` | Filter by name |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

The response uses the same paged shape as `GET /vehicles`.

### Get a user

`GET /users/{id}` returns the user. Users from another municipality and unknown
ids both return `404` with an identical body.

### Update a user

`PUT /users/{id}` updates the role and/or team. At least one of `role` or
`teamId` must be provided, otherwise `400` is returned.

```json
{
  "role": "FLEET_OPERATOR",
  "teamId": 2
}
```

A team from another municipality returns `400`.

### Change user status

`PATCH /users/{id}/status` activates or deactivates a user.

```json
{
  "status": "ACTIVE"
}
```

`status` is required. The updated user is returned.

## Teams

`GET /teams` returns the caller's municipality teams ordered by name. Requires
the session role `MUNICIPAL_ADMINISTRATOR`.

```json
[
  {
    "id": 1,
    "name": "Cleaning"
  }
]
```

## Payment history

`GET /payments` lists ledger movements for the authenticated municipal
administrator's municipality. `GET /payments/{id}` returns one movement and
returns `404` when the ID does not exist in that municipality. Both endpoints
require a `MUNICIPAL_ADMINISTRATOR` session; municipality IDs are never accepted
from request parameters.

The list supports these query parameters:

| Query parameter | Description |
| --- | --- |
| `teamId` | Optional positive team ID; a team outside the caller's municipality produces no matches |
| `from` | Optional ISO-8601 instant, inclusive; defaults to the start of the ledger timeline |
| `to` | Optional ISO-8601 instant, exclusive; defaults to the end of the ledger timeline |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

When both bounds are provided, `from` must be earlier than `to`; otherwise the
API returns `400`. The list uses the standard paged response shape. Each list
item and detail response has this shape:

```json
{
  "id": 17,
  "teamId": 3,
  "teamName": "Parks and Gardens",
  "workerId": 8,
  "workerName": "Paulo Silva",
  "vehicleId": 12,
  "vehicleSerial": "MT-EB-12",
  "date": "2026-03-10T12:30:00Z",
  "type": "OVERTIME_CHARGE",
  "amount": 2.50,
  "testTransaction": true
}
```

`testTransaction: true` identifies a test ledger entry. It has no real
monetary effect; this backend does not connect to a real payment provider.
## Versioned municipal rules

`GET /municipalities/me/rules`, `PUT /municipalities/me/rules`, and
`GET /municipalities/me/rules/history` require a `MUNICIPAL_ADMINISTRATOR`
session. The municipality is always taken from that session; the API does not
accept a municipality ID as a target.

`PUT` creates a complete, immutable rules version effective immediately at the
server timestamp. `GET` returns the version in force now; history is ordered
newest version first. Existing municipalities are migrated to version 1 using
their current reservation/payment settings and team/type restrictions. Existing
hub limits are converted to the most common min/max pair in that municipality;
new municipalities start with no hub limits. The initial availability target
is 90%.

```json
{
  "maxTripDurationMinutes": 120,
  "minimumBatteryPercent": 25,
  "pickupWindowMinutes": 15,
  "hubMinimumOccupancy": 2,
  "hubMaximumOccupancy": 5,
  "depositAmount": 10.00,
  "overtimeRatePerMinute": 0.50,
  "availabilityTargetPercent": 90,
  "restrictedVehicleTypes": [
    { "teamId": 4, "vehicleTypeIds": [12] }
  ]
}
```

`maxTripDurationMinutes` and `pickupWindowMinutes` must be positive;
`minimumBatteryPercent` and `availabilityTargetPercent` are from 0 to 100;
hub occupancy limits may be omitted or non-negative and the minimum cannot
exceed the maximum. Deposit and overtime amounts are non-negative EUR amounts.
Restricted teams and vehicle types must belong to the caller's municipality.
The restriction list replaces the previous list in the new version.

Reservations store both the selected version and a full rule snapshot. Deposit
holds and subsequent ledger entries retain the same snapshot. A later rules
change therefore applies only to reservations created after that version took
effect; trip overtime uses the maximum duration and rate from the reservation's
snapshot.

## Municipal dashboard

The following endpoints require a `MUNICIPAL_ADMINISTRATOR` session. Municipality
scope is always derived from that session. `from` and `to` are optional ISO-8601
instants and must be provided together; they select the half-open interval
`[from,to)`. Without a period, the dashboard uses the available history through
the current time. A supplied `hubId` must belong to the caller's municipality.

- `GET /dashboard/kpis?from=...&to=...&hubId=...` returns utilization,
  availability versus the current municipal target, and trips grouped by the
  UTC date on which each trip started.
- `GET /dashboard/repair-time?from=...&to=...&hubId=...` returns the average
  repair duration in decimal hours for tickets closed in the selected period.
  Duration is `closed_at - started_at`; tickets without a start time are omitted.
  The average is `null` when no qualifying tickets exist.
- `GET /dashboard/hub-distribution?hubId=...` returns current counts of
  non-deleted vehicles at each hub; a hub filter returns only that hub.
- `GET /dashboard/technical` reports API request count, average and p95
  latency, HTTP 5xx error rate, average telemetry reception delay, and
  municipality-scoped active health alerts for the last five minutes.
- `GET /dashboard/alerts/{id}` returns the component, threshold, observed
  value, state, and up to 20 recent HTTP 5xx errors for that municipality.
  An alert belonging to another municipality returns `404`.

Utilization is trip time overlapping the selected period divided by the
selected period's hours multiplied by the current active, non-deleted fleet
size. Availability is ready vehicle-hours divided by observed vehicle-hours;
a vehicle is ready when its recorded vehicle status and availability status
are both `AVAILABLE`. Historical readiness begins at the first recorded status
event; vehicles without status history do not contribute to historical
availability. Active/deleted state and hub assignment use their current values
because historical activation and hub-transfer events are not retained.
When the fleet denominator is zero, utilization is `0`, availability and
target attainment are `null`, and `tripsPerDay` is empty.

Authenticated API requests are tagged with the municipality from the session;
only HTTP 5xx responses count toward error rate. The health monitor evaluates a
rolling five-minute window every minute. A municipality is degraded at an API
5xx rate of 5% or higher, or an average telemetry delay of 60 seconds or
higher. It creates one active alert per municipality and component, sends an
in-app notification to active municipal administrators, and recovers the alert
when the metric falls below its threshold. Thresholds, window, and schedule
are application settings:
`DASHBOARD_HEALTH_ERROR_RATE_THRESHOLD_PERCENT`,
`DASHBOARD_HEALTH_TELEMETRY_DELAY_THRESHOLD_SECONDS`,
`DASHBOARD_HEALTH_WINDOW_SECONDS`, and
`DASHBOARD_HEALTH_SCHEDULER_DELAY_MS`.

## Municipal payment configuration

`GET /municipalities/me/payment-config` and `PUT
/municipalities/me/payment-config` require a `MUNICIPAL_ADMINISTRATOR` session.
The PUT creates a new municipal rules version, preserving all other current
rules. Values are decimal EUR amounts; `overtimeRatePerMinute` is charged for
each whole minute beyond the maximum duration captured by the reservation.
Both values default to zero and must be non-negative.

```json
{
  "depositAmount": 10.00,
  "overtimeRatePerMinute": 0.50
}
```

The response and request contain non-negative `depositAmount` and
`overtimeRatePerMinute` values in EUR. Both default to zero. Configuration
changes affect reservations created afterwards; trip close uses the overtime
rate and maximum duration captured in that reservation's rules version.

Every team has a payment account whose balance is derived from its ledger
entries. Ledger entries identify the municipality, team account, worker,
vehicle, type, signed amount, and an immutable rule snapshot. Deposit holds and
overtime charges are positive debits; deposit releases are negative credits.
Every entry has `testTransaction: true`. The adapter only records test ledger
entries; there is no real payment provider or money-transfer path.

Creating a scheduled reservation or immediate use records a deposit hold using
the deposit setting in the current rules version in the same transaction. If the payment adapter
fails, the reservation creation rolls back. Closing a trip releases the held
deposit and charges overtime per whole minute beyond the maximum duration
captured when the reservation was created. No overtime entry is created when
there is no overtime. Cancelling a confirmed reservation or expiring an
uncollected reservation also releases its held deposit.

## Maintenance tickets

`POST /tickets` creates an `OPEN` manual ticket for a vehicle in the fleet
operator's municipality. The supported fault types are `motor_overheat`,
`battery_failure`, `gps_failure`, `brake_failure`, and `lock_failure`.
Severity is `LOW`, `MEDIUM`, `HIGH`, or `CRITICAL`. The response includes the
severity-based deadline and the new ticket reference.
Default repair windows are 72h, 24h, 8h, and 2h for those severities,
respectively; a municipality's saved severity rule overrides its default.

`POST /tickets/reports` accepts multipart form data from an active field worker.
It requires `vehicleId` and a non-blank `description` of up to 2,000 characters;
the optional `photo` must be JPEG, PNG, or WebP and no larger than 5 MiB. The
report creates an open `other` ticket with `MEDIUM` severity, records the worker
as reporter, and stores the source as `FIELD_REPORT`. The ticket response and
operator queue include the description and reporter.

Photos are stored under `TICKET_PHOTO_STORAGE_DIR`, defaulting to
`/var/lib/movingtrees/ticket-photos`. The main Compose stack persists this
directory in the `ticket_photos` volume. The backend accepts request bodies up
to 6 MiB to allow multipart overhead; the NGINX proxy returns `413 Payload Too
Large` with a JSON error for requests exceeding that limit.

Telemetry `FAULT` events automatically create tickets with source `TELEMETRY`.
Fault codes map to the matching ticket type, the event severity is preserved,
and the deadline uses the municipality's SLA for that severity. Repeated events
for an open vehicle/fault ticket are linked to its history; a higher severity
promotes the ticket without extending its existing deadline. A different fault
creates a separate ticket.

Any maintenance ticket whose status is not `CLOSED` blocks new reservations for
its vehicle. Closing the final ticket for a vehicle in `MAINTENANCE` restores its
lifecycle status to `AVAILABLE` when the vehicle is active, its battery meets the
municipality's minimum reservation level, and no other non-closed ticket exists.
The system transition is recorded in vehicle status history. If any of these
conditions is not met, the vehicle stays in `MAINTENANCE`; the remaining
reservation rules still apply.

```json
{
  "vehicleId": 10,
  "type": "brake_failure",
  "severity": "HIGH"
}
```

`GET /tickets` returns a paged list for the operator's municipality. Optional
filters are `status`, `severity`, `vehicleId`, `assigneeId`, and `overdue`.
Results are ordered by deadline, then ticket ID. `overdue=true` means the
deadline has passed and the ticket is not closed; `overdue=false` includes
tickets whose deadline has not passed and closed tickets.
Each ticket summary includes its `source` (`MANUAL` or `TELEMETRY`).

`GET /tickets/{id}` returns the ticket, its complete chronological history, and
the interventions recorded for it. A ticket outside the caller's municipality is
returned as `404 Not Found`. Telemetry fault entries use
`eventType: "TELEMETRY_LINKED"` and include
`telemetryEventId`, `telemetryEventType`, `telemetryEventTime`, `faultType`, and
`faultSeverity`. Their event snapshots remain available in ticket history after
the source telemetry rows expire from the 30-day telemetry store.

`GET /tickets/{id}/photo` returns the stored image bytes with their validated
content type. It is available to active fleet operators in the ticket's
municipality and to the active technician assigned to that ticket. A ticket
outside the caller's municipality, or a ticket without an available photo,
returns `404 Not Found`.

`GET /technicians` is available to fleet operators and returns active
`FIELD_TECHNICIAN` users from their municipality, ordered by name.

`GET /technician/tickets` is available to a signed-in `FIELD_TECHNICIAN` and
returns the tickets assigned to that caller in their municipality. Closed tickets
are excluded. Results are ordered by urgency (`CRITICAL`, `HIGH`, `MEDIUM`,
`LOW`), then by repair deadline and ticket ID. Each entry includes the fault
type, vehicle ID and serial, and the vehicle's current hub ID and name.

`GET /tickets/{id}/interventions` lists the interventions recorded for a ticket
in chronological order, then by intervention ID. It is available to the active
fleet operator in the ticket's municipality and to the active technician assigned
to that ticket. A ticket outside the caller's municipality returns `404`;
callers without access or technicians not assigned to the ticket receive `403`.

`POST /tickets/{id}/interventions` records work performed on an assigned ticket.
Only the active `FIELD_TECHNICIAN` assigned to the ticket may call it. The
request requires an intervention `type` of `INSPECTION`, `REPAIR`, or
`BATTERY_REPLACEMENT`; `notes` are optional except for `REPAIR`, where a
non-blank value of up to 2,000 characters is required. The intervention is
stored in the ticket details and the vehicle's maintenance history. Unknown
tickets return `404`, callers without access return `403`, and `CLOSED` tickets
return `409`.

```json
{
  "type": "REPAIR",
  "notes": "Replaced the front brake pad"
}
```

`PATCH /tickets/{id}/status` accepts `IN_PROGRESS`, `RESOLVED`, or `CLOSED` as
the next status. Only sequential transitions are allowed. The fleet operator
or the active technician assigned to the ticket may advance it; each transition
records its timestamp and appears in ticket history. Closing the last
non-closed ticket can also return a vehicle in `MAINTENANCE` to `AVAILABLE`, as
described above.

The deadline monitor creates an in-app notification once when an open ticket
enters its 24-hour deadline window and once when it becomes overdue. Closed
tickets are ignored. `GET /notifications/maintenance` returns the authenticated
operator's maintenance notifications, newest first; each notification includes
the ticket ID, alert type, message, and signed remaining seconds.
Automatic fault tickets also create a `TICKET_CREATED` notification for each
active fleet operator in the vehicle's municipality.

## Notifications

`GET /notifications` returns the current user's in-app notifications, newest
first. Notifications are private to their recipient; the current user's identity
is read from the session.

| Query parameter | Description |
| --- | --- |
| `unread` | Optional; `true` returns only unread notifications, default `false` |
| `page` | Zero-based page number; default `0` |
| `size` | Page size from `1` to `100`; default `20` |

Entries are ordered by `createdAt` descending and then by notification `id`
descending, so notifications created at the same time keep a stable order across
pages. Each entry includes its type, reference, read state, and creation time.
Vehicle fault notifications use type `VEHICLE_FAULT` and the vehicle serial as
their reference.

`PATCH /notifications/{id}/read` marks one of the current user's notifications
as read and returns `204 No Content`. Repeating the request for an already read
notification also returns `204`. An unknown notification returns `404`, while
a notification owned by another user returns `403` and is not changed.

```json
{
  "content": [
    {
      "id": 7,
      "type": "VEHICLE_FAULT",
      "reference": "MT-EB-01",
      "read": false,
      "createdAt": "2026-01-01T09:00:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

Missing or invalid paging parameters return `400`.
