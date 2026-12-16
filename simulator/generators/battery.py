import math
import random

from simulator.generators.base import TelemetryGenerator


class BatteryGenerator(TelemetryGenerator):
    event_type = "battery"
    INITIAL_MIN_PERCENT = 50.0
    INITIAL_MAX_PERCENT = 100.0

    def __init__(
        self,
        publisher,
        seed=None,
        speed_meters_per_second=4.0,
        drain_wh_per_kilometer=10.0,
        recharge_watts=360.0,
    ):
        super().__init__(publisher)
        rates = (
            speed_meters_per_second,
            drain_wh_per_kilometer,
            recharge_watts,
        )
        if any(not math.isfinite(rate) or rate <= 0 for rate in rates):
            raise ValueError("Battery rates must be positive finite numbers")
        self.random = random.Random(seed)
        self.speed_meters_per_second = speed_meters_per_second
        self.drain_wh_per_kilometer = drain_wh_per_kilometer
        self.recharge_watts = recharge_watts
        self.energy_wh = {}

    def tick(self, vehicle, elapsed_seconds=1.0, context=None):
        if not math.isfinite(elapsed_seconds) or elapsed_seconds <= 0:
            raise ValueError("Elapsed time must be a positive finite number")
        if context is None or "gps" not in context:
            raise ValueError("Battery generation requires the latest GPS state")

        capacity_wh = vehicle.battery_capacity_wh
        if not isinstance(capacity_wh, int) or capacity_wh <= 0:
            raise ValueError("Vehicle battery capacity must be a positive integer")

        if vehicle.serial not in self.energy_wh:
            initial_level = self.random.uniform(
                self.INITIAL_MIN_PERCENT,
                self.INITIAL_MAX_PERCENT,
            )
            self.energy_wh[vehicle.serial] = capacity_wh * initial_level / 100

        energy_wh = self.energy_wh[vehicle.serial]
        gps_data = context["gps"]
        if gps_data["moving"]:
            distance_kilometers = (
                self.speed_meters_per_second * elapsed_seconds / 1000
            )
            energy_wh -= self.drain_wh_per_kilometer * distance_kilometers
        elif gps_data["hub_id"] is not None:
            energy_wh += self.recharge_watts * elapsed_seconds / 3600

        energy_wh = min(float(capacity_wh), max(0.0, energy_wh))
        self.energy_wh[vehicle.serial] = energy_wh
        level = energy_wh / capacity_wh * 100
        data = {"battery_level": level}
        self._publish(vehicle, data)
        return data
