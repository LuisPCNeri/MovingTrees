import json
from unittest.mock import Mock, patch

import pytest
from unittest.mock import MagicMock

from simulator.registry import Vehicle, fetch_registry, parse_registry
from simulator.routes import HubLocation


SNAPSHOT = {
    "vehicles": [
        {
            "serial": "MT-EB-01",
            "municipality": "demo-municipality",
            "hub": "central-hub",
            "batteryCapacityWh": 500,
        },
        {
            "serial": "MT-CB-01",
            "municipality": "demo-municipality",
            "hub": "botanical-hub",
            "batteryCapacityWh": 750,
        },
    ],
    "hubs": [
        {
            "municipality": "demo-municipality",
            "hub": "central-hub",
            "latitude": 38.7223,
            "longitude": -9.1393,
        },
        {
            "municipality": "demo-municipality",
            "hub": "botanical-hub",
            "latitude": 38.7238,
            "longitude": -9.1358,
        },
    ],
}


@pytest.mark.requirements("MT-43")
def test_parses_registered_vehicles_and_database_hubs():
    vehicles, locations = parse_registry(SNAPSHOT)

    assert vehicles == [
        Vehicle("MT-EB-01", "demo-municipality", "central-hub", 500),
        Vehicle("MT-CB-01", "demo-municipality", "botanical-hub", 750),
    ]
    assert locations == {
        ("demo-municipality", "central-hub"): HubLocation(38.7223, -9.1393),
        ("demo-municipality", "botanical-hub"): HubLocation(38.7238, -9.1358),
    }


@pytest.mark.parametrize(
    "field",
    ["serial", "municipality", "hub", "batteryCapacityWh"],
)
def test_rejects_missing_vehicle_fields(field):
    payload = json.loads(json.dumps(SNAPSHOT))
    del payload["vehicles"][0][field]

    with pytest.raises(ValueError):
        parse_registry(payload)


def test_rejects_duplicate_vehicle_serials():
    payload = json.loads(json.dumps(SNAPSHOT))
    payload["vehicles"][1]["serial"] = payload["vehicles"][0]["serial"]

    with pytest.raises(ValueError, match="Duplicate vehicle serial"):
        parse_registry(payload)


def test_rejects_invalid_battery_capacity():
    payload = json.loads(json.dumps(SNAPSHOT))
    payload["vehicles"][0]["batteryCapacityWh"] = 0

    with pytest.raises(ValueError, match="batteryCapacityWh"):
        parse_registry(payload)


def test_rejects_vehicle_with_unregistered_hub():
    payload = json.loads(json.dumps(SNAPSHOT))
    payload["vehicles"][0]["hub"] = "missing-hub"

    with pytest.raises(ValueError, match="No coordinates configured"):
        parse_registry(payload)


def test_fetches_registry_with_service_api_key():
    response = MagicMock()
    response.__enter__ = Mock(return_value=response)
    response.__exit__ = Mock(return_value=False)
    response.read.return_value = json.dumps(SNAPSHOT).encode()

    with patch("simulator.registry.urlopen", return_value=response) as urlopen:
        vehicles, locations = fetch_registry(
            "http://backend/internal/simulator/fleet",
            "test-api-key",
            attempts=1,
        )

    request = urlopen.call_args.args[0]
    assert request.get_header("X-simulator-api-key") == "test-api-key"
    assert vehicles[0].battery_capacity_wh == 500
    assert locations[("demo-municipality", "central-hub")] == HubLocation(
        38.7223,
        -9.1393,
    )


def test_retries_temporary_registry_unavailability():
    response = MagicMock()
    response.__enter__ = Mock(return_value=response)
    response.__exit__ = Mock(return_value=False)
    response.read.return_value = json.dumps(SNAPSHOT).encode()

    with (
        patch(
            "simulator.registry.urlopen",
            side_effect=[OSError("backend starting"), response],
        ) as urlopen,
        patch("simulator.registry.time.sleep"),
    ):
        vehicles, _ = fetch_registry(
            "http://backend/internal/simulator/fleet",
            "test-api-key",
            attempts=2,
        )

    assert urlopen.call_count == 2
    assert len(vehicles) == 2
