import math
import os
from dataclasses import dataclass


@dataclass(frozen=True)
class SimulatorConfig:
    publish_rate: float = 1.0
    vehicle_count: int = 10
    fault_probability: float = 0.01
    registry_url: str = "http://localhost:8080/internal/simulator/fleet"
    registry_api_key: str = "local-simulator-api-key"
    metrics_port: int = 0

    @classmethod
    def from_env(cls):
        rate_value = os.getenv("PUBLISH_RATE", "1")
        count_value = os.getenv("VEHICLE_COUNT", "10")

        try:
            publish_rate = float(rate_value)
        except ValueError as error:
            raise ValueError("PUBLISH_RATE must be a positive number") from error
        if not math.isfinite(publish_rate) or publish_rate <= 0:
            raise ValueError("PUBLISH_RATE must be a positive number")

        try:
            vehicle_count = int(count_value)
        except ValueError as error:
            raise ValueError("VEHICLE_COUNT must be a positive integer") from error
        if vehicle_count <= 0:
            raise ValueError("VEHICLE_COUNT must be a positive integer")

        probability_value = os.getenv("FAULT_PROBABILITY", "0.01")
        try:
            fault_probability = float(probability_value)
        except ValueError as error:
            raise ValueError(
                "FAULT_PROBABILITY must be a number between 0 and 1"
            ) from error
        if not math.isfinite(fault_probability) or not 0 <= fault_probability <= 1:
            raise ValueError("FAULT_PROBABILITY must be a number between 0 and 1")

        registry_url = os.getenv(
            "SIMULATOR_REGISTRY_URL",
            "http://localhost:8080/internal/simulator/fleet",
        )
        registry_api_key = os.getenv(
            "SIMULATOR_API_KEY",
            "local-simulator-api-key",
        )
        if not registry_url.strip():
            raise ValueError("SIMULATOR_REGISTRY_URL must not be empty")
        if not registry_api_key.strip():
            raise ValueError("SIMULATOR_API_KEY must not be empty")

        metrics_value = os.getenv("METRICS_PORT", "0")
        try:
            metrics_port = int(metrics_value)
        except ValueError as error:
            raise ValueError("METRICS_PORT must be between 0 and 65535") from error
        if not 0 <= metrics_port <= 65535:
            raise ValueError("METRICS_PORT must be between 0 and 65535")

        return cls(
            publish_rate=publish_rate,
            vehicle_count=vehicle_count,
            fault_probability=fault_probability,
            registry_url=registry_url,
            registry_api_key=registry_api_key,
            metrics_port=metrics_port,
        )
