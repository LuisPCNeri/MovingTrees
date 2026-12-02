# API reference

Base URL:

- Docker Compose: `http://localhost:8081`
- Backend started directly: `http://localhost:8080`

The generated OpenAPI documentation is available at:

- `/v3/api-docs`
- `/v3/api-docs.yaml`
- `/swagger-ui/index.html`

## Authentication

User endpoints require an authenticated HTTP session. Vehicle and vehicle-type
operations require the session role `FLEET_OPERATOR`; the operator's
`municipalityId` is read from the same session and scopes every lookup and
write.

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
| `400` | Invalid body, paging, filter, or vehicle-type/hub assignment |
| `401` | Missing or incorrect simulator API key |
| `403` | Caller is not a fleet operator or has no municipality |
| `404` | Resource not found in the caller's municipality |
| `409` | Duplicate vehicle type name, duplicate vehicle serial, vehicle type still in use, or vehicle actively in use |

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
| `PUT` | `/vehicles/{id}` | Update a vehicle | `200` |
| `DELETE` | `/vehicles/{id}` | Soft-delete an idle vehicle | `204` |
| `GET` | `/internal/simulator/fleet` | Fleet snapshot for the simulator | `200` |

User and team endpoints are documented in the generated OpenAPI document.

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
New vehicles start with status `AVAILABLE`.

Vehicle response:

```json
{
  "id": 1,
  "uniqueSerial": "MT-EB-01",
  "status": "AVAILABLE",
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

### Delete a vehicle

`DELETE /vehicles/{id}` sets `deleted = true` without removing the row or its
foreign keys. Soft-deleted vehicles are excluded from vehicle inventory and
detail lookups. A vehicle with status `RESERVED` or `IN_USE` cannot be deleted.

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
