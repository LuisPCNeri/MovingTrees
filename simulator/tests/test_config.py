import pytest

from simulator.config import SimulatorConfig


def test_defaults(monkeypatch):
    monkeypatch.delenv("PUBLISH_RATE", raising=False)
    monkeypatch.delenv("VEHICLE_COUNT", raising=False)
    monkeypatch.delenv("FAULT_PROBABILITY", raising=False)
    monkeypatch.delenv("SIMULATOR_REGISTRY_URL", raising=False)
    monkeypatch.delenv("SIMULATOR_API_KEY", raising=False)
    monkeypatch.delenv("METRICS_PORT", raising=False)

    assert SimulatorConfig.from_env() == SimulatorConfig(
        publish_rate=1.0,
        vehicle_count=10,
    )


def test_reads_registry_settings(monkeypatch):
    monkeypatch.setenv(
        "SIMULATOR_REGISTRY_URL",
        "http://backend:8080/internal/simulator/fleet",
    )
    monkeypatch.setenv("SIMULATOR_API_KEY", "secret")

    config = SimulatorConfig.from_env()
    assert config.registry_url == "http://backend:8080/internal/simulator/fleet"
    assert config.registry_api_key == "secret"


def test_reads_fault_probability(monkeypatch):
    monkeypatch.setenv("FAULT_PROBABILITY", "0.25")

    assert SimulatorConfig.from_env().fault_probability == 0.25


def test_reads_rate_and_vehicle_count(monkeypatch):
    monkeypatch.setenv("PUBLISH_RATE", "2.5")
    monkeypatch.setenv("VEHICLE_COUNT", "20")

    assert SimulatorConfig.from_env() == SimulatorConfig(
        publish_rate=2.5,
        vehicle_count=20,
    )


@pytest.mark.parametrize("value", ["", "abc", "0", "-1", "nan", "inf"])
def test_rejects_invalid_publish_rate(monkeypatch, value):
    monkeypatch.setenv("PUBLISH_RATE", value)
    monkeypatch.setenv("VEHICLE_COUNT", "10")

    with pytest.raises(ValueError, match="PUBLISH_RATE"):
        SimulatorConfig.from_env()


@pytest.mark.parametrize("value", ["", "abc", "0", "-1", "1.5"])
def test_rejects_invalid_vehicle_count(monkeypatch, value):
    monkeypatch.setenv("PUBLISH_RATE", "1")
    monkeypatch.setenv("VEHICLE_COUNT", value)

    with pytest.raises(ValueError, match="VEHICLE_COUNT"):
        SimulatorConfig.from_env()


@pytest.mark.parametrize("value", ["abc", "-0.1", "1.01", "nan", "inf"])
def test_rejects_invalid_fault_probability(monkeypatch, value):
    monkeypatch.setenv("FAULT_PROBABILITY", value)

    with pytest.raises(ValueError, match="FAULT_PROBABILITY"):
        SimulatorConfig.from_env()


def test_reads_metrics_port(monkeypatch):
    monkeypatch.setenv("METRICS_PORT", "9102")

    assert SimulatorConfig.from_env().metrics_port == 9102


@pytest.mark.parametrize("value", ["-1", "65536", "abc"])
def test_rejects_invalid_metrics_port(monkeypatch, value):
    monkeypatch.setenv("METRICS_PORT", value)

    with pytest.raises(ValueError, match="METRICS_PORT"):
        SimulatorConfig.from_env()
