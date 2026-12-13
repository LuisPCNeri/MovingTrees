import { json, request } from './users'

/** The team/vehicle-type pairs a team may not reserve. */
export interface TeamRestriction {
  teamId: number
  vehicleTypeIds: number[]
}

// Mirrors UpdateMunicipalRulesRequest (docs/api.md, "Versioned municipal rules")
export interface RulesInput {
  maxTripDurationMinutes: number
  minimumBatteryPercent: number
  pickupWindowMinutes: number
  hubMinimumOccupancy: number | null
  hubMaximumOccupancy: number | null
  /** EUR */
  depositAmount: number
  /** EUR per minute over the maximum duration */
  overtimeRatePerMinute: number
  availabilityTargetPercent: number
  restrictedVehicleTypes: TeamRestriction[]
}

/** The version in force: a new PUT creates the next version, effective immediately. */
export interface MunicipalRules extends RulesInput {
  id: number
  version: number
  effectiveAt: string
}

export function getRules(signal?: AbortSignal): Promise<MunicipalRules> {
  return request('/municipalities/me/rules', { signal })
}

export function saveRules(body: RulesInput): Promise<MunicipalRules> {
  return request('/municipalities/me/rules', json('PUT', body))
}
