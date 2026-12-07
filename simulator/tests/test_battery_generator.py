from unittest.mock import Mock

import pytest

from simulator.generators.battery import BatteryGenerator
from simulator.registry import Vehicle


VEHICLE = Vehicle("MT-EB-01", "demo-municipality", "central-hub")
MOVING = {"moving": True, "hub_id": None}
AT_HUB = {"moving": False, "hub_id": "central-hub"}


@pytest.mark.requirements("MT-43")
def test_initial_battery_is_repeatable_with_fixed_seed():
    first = BatteryGenerator(Mock(), seed=42).tick(
        VEHICLE,
        context={"gps": MOVING},
    )
    second = BatteryGenerator(Mock(), seed=42).tick(
        VEHICLE,
        context={"gps": MOVING},
    )

    assert first == second


@pytest.mark.requirements("MT-43")
def test_battery_remains_within_zero_and_one_hundred_percent():
    publisher = Mock()
    generator = BatteryGenerator(publisher, seed=42)

    depleted = generator.tick(
        VEHICLE,
        elapsed_seconds=1_000_000,
        context={"gps": MOVING},
    )
    charged = generator.tick(
        VEHICLE,
        elapsed_seconds=1_000_000,
        context={"gps": AT_HUB},
    )

    assert depleted["battery_level"] == 0
    assert 0 <= depleted["battery_level"] <= 100
    assert charged["battery_level"] == 100
    assert 0 <= charged["battery_level"] <= 100


@pytest.mark.requirements("MT-43")
def test_battery_decreases_monotonically_while_moving():
    generator = BatteryGenerator(Mock(), seed=42)
    levels = [
        generator.tick(
            VEHICLE,
            elapsed_seconds=60,
            context={"gps": MOVING},
        )["battery_level"]
        for _ in range(5)
    ]

    assert all(before > after for before, after in zip(levels, levels[1:]))


@pytest.mark.requirements("MT-43")
def test_recharge_rate_at_a_hub():
    generator = BatteryGenerator(Mock(), seed=42)
    generator.tick(VEHICLE, context={"gps": AT_HUB})
    starting_level = generator.energy_wh[VEHICLE.serial] / 500 * 100

    charged = generator.tick(
        VEHICLE,
        elapsed_seconds=10,
        context={"gps": AT_HUB},
    )

    assert charged["battery_level"] - starting_level == pytest.approx(0.2)


@pytest.mark.requirements("MT-43")
def test_capacity_is_used_for_energy_and_state_of_charge():
    small = Vehicle("MT-EB-01", "demo-municipality", "central-hub", 500)
    large = Vehicle("MT-CB-01", "demo-municipality", "botanical-hub", 900)
    generator = BatteryGenerator(Mock(), seed=42)
    generator.energy_wh[small.serial] = 400
    generator.energy_wh[large.serial] = 400

    small_event = generator.tick(small, context={"gps": MOVING})
    large_event = generator.tick(large, context={"gps": MOVING})

    assert small_event["battery_level"] == pytest.approx(79.992)
    assert large_event["battery_level"] == pytest.approx(44.44)
    assert generator.energy_wh[small.serial] == pytest.approx(
        generator.energy_wh[large.serial]
    )


@pytest.mark.requirements("MT-43")
def test_larger_capacity_charges_more_slowly_in_percentage_terms():
    small = Vehicle("MT-EB-01", "demo-municipality", "central-hub", 500)
    large = Vehicle("MT-CB-01", "demo-municipality", "botanical-hub", 900)
    generator = BatteryGenerator(Mock(), seed=42)
    generator.energy_wh[small.serial] = 100
    generator.energy_wh[large.serial] = 100

    small_event = generator.tick(
        small,
        elapsed_seconds=10,
        context={"gps": AT_HUB},
    )
    large_event = generator.tick(
        large,
        elapsed_seconds=10,
        context={"gps": AT_HUB},
    )

    assert small_event["battery_level"] == pytest.approx(20.2)
    assert large_event["battery_level"] == pytest.approx(11.2222, abs=0.001)
    assert small_event["battery_level"] > large_event["battery_level"]


def test_rejects_invalid_vehicle_capacity():
    generator = BatteryGenerator(Mock(), seed=42)
    invalid = Vehicle("MT-EB-01", "demo-municipality", "central-hub", 0)

    with pytest.raises(ValueError, match="battery capacity"):
        generator.tick(invalid, context={"gps": MOVING})
