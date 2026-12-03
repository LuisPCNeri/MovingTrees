# API reference

Base URL:

- Docker Compose: `http://localhost:8081`
- Backend started directly: `http://localhost:8080`

The generated OpenAPI documentation is available at:

- `/v3/api-docs`
- `/v3/api-docs.yaml`
- `/swagger-ui/index.html`

## Authentication

User, team, vehicle, and vehicle-type endpoints require an authenticated HTTP
session. User and team operations require the session role
`MUNICIPAL_ADMINISTRATOR`. Vehicle and vehicle-type operations require the
session role `FLEET_OPERATOR`. In every case the `municipalityId` is read from
the same session and scopes every lookup and write.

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
| `400` | Invalid body, paging, filter, user update, or vehicle-type/hub/team assignment |
| `401` | Missing or incorrect simulator API key |
| `403` | Caller lacks the required role or has no municipality |
| `404` | Resource not found in the caller's municipality |
| `409` | Duplicate username, duplicate vehicle type name, duplicate vehicle serial, vehicle type still in use, or vehicle actively in use |

## Endpoints

| Method | Path | Description | Success |
| --- | --- | --- | --- |
| `POST` | `/vehicle-types` | Create a vehicle type | `201` |
| `GET` | `/vehicle-types` | List the municipality's vehicle types | `200` |
| `PUT` | `/vehicle-types/{id}` | Update a vehicle type | `200` |
| `DELETE` | `/vehicle-types/{id}` | Delete an unused vehicle type | `204` |
| `POST` | `/vehicles` | Register a vehicle | `201` |
| `GET` | `/vehicles` | List the municipality's vehicles | `200` |
| `GET` | `/vehicles/{id}` | Get a vehicle | `200` |
| `GET` | `/vehicles/{id}/status-history` | View a vehicle's status history | `200` |
| `PUT` | `/vehicles/{id}` | Update a vehicle | `200` |
| `PATCH` | `/vehicles/{id}/activation` | Activate or deactivate a vehicle | `200` |
| `DELETE` | `/vehicles/{id}` | Soft-delete an idle vehicle | `204` |
| `GET` | `/fleet/summary` | Count the municipality's vehicles by status | `200` |
| `GET` | `/internal/simulator/fleet` | Fleet snapshot for the simulator | `200` |
| `POST` | `/users` | Create a user | `201` |
| `GET` | `/users` | List the municipality's users | `200` |
| `GET` | `/users/{id}` | Get a user | `200` |
| `PUT` | `/users/{id}` | Update a user's role and/or team | `200` |
| `PATCH` | `/users/{id}/status` | Activate or deactivate a user | `200` |
| `GET` | `/teams` | List the municipality's teams | `200` |

## Vehicle types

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
  }
}
```

The `hub.name` field contains the hub code.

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
status `RESERVED` or `IN_USE` cannot be updated.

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

### Delete a vehicle

`DELETE /vehicles/{id}` sets `deleted = true` without removing the row or its
foreign keys. Soft-deleted vehicles are excluded from vehicle inventory and
detail lookups, but remain available through `GET /vehicles/{id}/status-history`.
A vehicle with status `RESERVED` or `IN_USE` cannot be deleted.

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
