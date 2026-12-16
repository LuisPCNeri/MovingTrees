/** A municipal rules version as the backend returns it, with the documented defaults; `extra` overrides fields. */
export const rulesVersion = (n: number, effectiveAt: string, extra = {}) => ({
  id: n,
  version: n,
  effectiveAt,
  maxTripDurationMinutes: 240,
  minimumBatteryPercent: 25,
  pickupWindowMinutes: 15,
  hubMinimumOccupancy: null as number | null,
  hubMaximumOccupancy: null as number | null,
  depositAmount: 10,
  overtimeRatePerMinute: 0.5,
  availabilityTargetPercent: 90,
  restrictedVehicleTypes: [] as { teamId: number; vehicleTypeIds: number[] }[],
  ...extra,
})
