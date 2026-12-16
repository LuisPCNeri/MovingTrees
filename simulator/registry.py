import json
import time
from dataclasses import dataclass
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from simulator.routes import load_hub_locations


@dataclass(frozen=True)
class Vehicle:
    serial: str
    municipality: str
    hub: str
    battery_capacity_wh: int = 500


def parse_registry(payload):
    if not isinstance(payload, dict):
        raise ValueError("Fleet registry response must be a JSON object")
    vehicle_records = payload.get("vehicles")
    if not isinstance(vehicle_records, list) or not vehicle_records:
        raise ValueError("Fleet registry must contain a non-empty vehicles array")

    vehicles = []
    serials = set()
    for index, record in enumerate(vehicle_records):
        if not isinstance(record, dict):
            raise ValueError(f"Vehicle at index {index} must be a JSON object")

        values = {}
        for field in ("serial", "municipality", "hub"):
            value = record.get(field)
            if not isinstance(value, str) or not value.strip():
                raise ValueError(
                    f"Vehicle at index {index} must have a non-empty string {field}"
                )
            values[field] = value.strip()

        battery_capacity_wh = record.get("batteryCapacityWh")
        if type(battery_capacity_wh) is not int or battery_capacity_wh <= 0:
            raise ValueError(
                f"Vehicle at index {index} must have a positive integer batteryCapacityWh"
            )

        if values["serial"] in serials:
            raise ValueError(f"Duplicate vehicle serial: {values['serial']}")
        serials.add(values["serial"])
        values["battery_capacity_wh"] = battery_capacity_wh
        vehicles.append(Vehicle(**values))

    hub_locations = load_hub_locations(payload.get("hubs"))
    for vehicle in vehicles:
        if (vehicle.municipality, vehicle.hub) not in hub_locations:
            raise ValueError(
                f"No coordinates configured for hub {vehicle.hub} "
                f"in municipality {vehicle.municipality}"
            )
    return vehicles, hub_locations


def fetch_registry(url, api_key, attempts=30, timeout=3):
    if not url or not url.strip():
        raise ValueError("Fleet registry URL must not be empty")
    if not api_key or not api_key.strip():
        raise ValueError("Fleet registry API key must not be empty")
    if attempts <= 0:
        raise ValueError("Registry fetch attempts must be positive")

    request = Request(
        url,
        headers={
            "Accept": "application/json",
            "X-Simulator-Api-Key": api_key,
        },
    )
    last_error = None
    for attempt in range(attempts):
        try:
            with urlopen(request, timeout=timeout) as response:
                try:
                    payload = json.loads(response.read())
                except json.JSONDecodeError as error:
                    raise ValueError("Fleet registry returned invalid JSON") from error
            return parse_registry(payload)
        except HTTPError as error:
            if error.code < 500 and error.code != 429:
                raise ValueError(
                    f"Fleet registry rejected request with HTTP {error.code}"
                ) from error
            last_error = error
        except (URLError, TimeoutError, OSError) as error:
            last_error = error

        if attempt + 1 < attempts:
            time.sleep(min(2.0, 0.25 * (2**attempt)))

    raise ValueError(
        f"Fleet registry unavailable after {attempts} attempts: {last_error}"
    ) from last_error
