import math
import random

from simulator.generators.base import TelemetryGenerator


class FaultGenerator(TelemetryGenerator):
    event_type = "fault"
    publishes_every_tick = False
    ALLOWED_FAULT_TYPES = (
        "motor_overheat",
        "battery_failure",
        "gps_failure",
        "brake_failure",
        "lock_failure",
    )
    SEVERITIES = ("low", "medium", "high", "critical")
    FAULT_SEVERITIES = {
        "motor_overheat": ("high", "critical"),
        "battery_failure": ("high", "critical"),
        "gps_failure": ("low", "medium"),
        "brake_failure": ("critical",),
        "lock_failure": ("medium", "high"),
    }

    def __init__(self, publisher, probability=0.01, seed=None):
        super().__init__(publisher)
        if not math.isfinite(probability) or not 0 <= probability <= 1:
            raise ValueError("Fault probability must be between 0 and 1")
        self.probability = probability
        self.random = random.Random(seed)

    def tick(self, vehicle, elapsed_seconds=1.0, context=None):
        if self.random.random() >= self.probability:
            return None

        fault_type = self.random.choice(self.ALLOWED_FAULT_TYPES)
        severity = self.random.choice(self.FAULT_SEVERITIES[fault_type])
        return self.emit_specific_fault(vehicle, fault_type, severity)

    def emit_specific_fault(self, vehicle, fault_type, severity):
        data = self.payload_for_specific_fault(fault_type, severity)
        self._publish(vehicle, data)
        return data

    @classmethod
    def payload_for_specific_fault(cls, fault_type, severity):
        if fault_type not in cls.ALLOWED_FAULT_TYPES:
            raise ValueError(f"Unsupported fault type: {fault_type}")
        if severity not in cls.FAULT_SEVERITIES[fault_type]:
            raise ValueError(f"Unsupported severity {severity} for fault type {fault_type}")
        return {"fault_type": fault_type, "severity": severity}
