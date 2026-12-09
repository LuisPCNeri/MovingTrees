import json
from unittest.mock import Mock, patch
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator, FormatChecker

from simulator.generators.fault import FaultGenerator
from simulator.publisher import SCHEMA_PATH, TelemetryPublisher
from simulator.registry import Vehicle


VEHICLE = Vehicle("MT-EB-01", "demo-municipality", "central-hub")


def run_faults(seed, probability, count=1000):
    publisher = Mock()
    generator = FaultGenerator(publisher, probability=probability, seed=seed)
    events = [
        generator.tick(VEHICLE)
        for _ in range(count)
    ]
    return [event for event in events if event is not None], publisher


def test_fault_types_and_severities_are_from_the_shared_allowed_values():
    events, _ = run_faults(seed=42, probability=1, count=100)

    assert {event["fault_type"] for event in events} <= set(
        FaultGenerator.ALLOWED_FAULT_TYPES
    )
    assert {event["severity"] for event in events} <= set(FaultGenerator.SEVERITIES)
    assert all(
        event["severity"] in FaultGenerator.FAULT_SEVERITIES[event["fault_type"]]
        for event in events
    )


def test_fault_type_list_matches_shared_schema():
    schema = json.loads(Path(SCHEMA_PATH).read_text(encoding="utf-8"))
    fault_schema = next(
        branch
        for branch in schema["oneOf"]
        if branch["properties"]["event_type"]["const"] == "fault"
    )
    schema_types = fault_schema["properties"]["data"]["properties"]["fault_type"][
        "enum"
    ]

    assert list(FaultGenerator.ALLOWED_FAULT_TYPES) == schema_types


def test_fault_severity_map_matches_shared_schema():
    schema = json.loads(Path(SCHEMA_PATH).read_text(encoding="utf-8"))
    fault_schema = next(
        branch
        for branch in schema["oneOf"]
        if branch["properties"]["event_type"]["const"] == "fault"
    )
    severity_branches = fault_schema["properties"]["data"]["oneOf"]
    schema_map = {
        branch["properties"]["fault_type"]["const"]: tuple(
            branch["properties"]["severity"]["enum"]
        )
        for branch in severity_branches
    }

    assert schema_map == FaultGenerator.FAULT_SEVERITIES


def test_brake_failures_are_always_critical():
    generator = FaultGenerator(Mock(), probability=1, seed=42)
    with (
        patch.object(generator.random, "random", return_value=0),
        patch.object(
            generator.random,
            "choice",
            side_effect=["brake_failure", "critical"],
        ),
    ):
        event = generator.tick(VEHICLE)

    assert event == {"fault_type": "brake_failure", "severity": "critical"}


def test_requested_fault_emits_the_exact_schema_valid_payload():
    client = Mock()
    publisher = TelemetryPublisher(client, "localhost", 1883)
    generator = FaultGenerator(publisher, probability=0)

    data = generator.emit_specific_fault(VEHICLE, "motor_overheat", "critical")

    assert data == {"fault_type": "motor_overheat", "severity": "critical"}
    topic, message = client.publish.call_args.args
    qos = client.publish.call_args.kwargs["qos"]
    payload = json.loads(message)
    assert topic == "telemetry/demo-municipality/MT-EB-01"
    assert payload["event_type"] == "fault"
    assert payload["vehicle_id"] == "MT-EB-01"
    assert payload["data"] == data
    assert qos == 1
    Draft202012Validator(
        json.loads(Path(SCHEMA_PATH).read_text(encoding="utf-8")),
        format_checker=FormatChecker(),
    ).validate(payload)


def test_rejects_fault_injection_with_unknown_type_or_invalid_severity():
    generator = FaultGenerator(Mock(), probability=0)

    with pytest.raises(ValueError, match="Unsupported fault type"):
        generator.emit_specific_fault(VEHICLE, "unknown_fault", "critical")
    with pytest.raises(ValueError, match="Unsupported severity"):
        generator.emit_specific_fault(VEHICLE, "brake_failure", "high")


def test_fault_frequency_is_seeded_and_respects_probability():
    first_events, _ = run_faults(seed=17, probability=0.1)
    second_events, _ = run_faults(seed=17, probability=0.1)

    assert first_events == second_events
    assert 70 <= len(first_events) <= 130


def test_zero_probability_emits_no_faults():
    events, publisher = run_faults(seed=42, probability=0)

    assert events == []
    publisher.publish.assert_not_called()


@pytest.mark.parametrize("probability", [-0.1, 1.1, float("nan"), float("inf")])
def test_rejects_invalid_probability(probability):
    with pytest.raises(ValueError, match="Fault probability"):
        FaultGenerator(Mock(), probability=probability)
