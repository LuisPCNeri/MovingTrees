import { euros } from '../format'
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

/** Every version, newest first. */
export function listRulesHistory(signal?: AbortSignal): Promise<MunicipalRules[]> {
  return request('/municipalities/me/rules/history', { signal })
}

const limit = (n: number | null) => (n === null ? 'No limit' : `${n} vehicles`)

/** Each scalar rule with its label and how to show its value. */
export const RULE_FIELDS: [key: Exclude<keyof RulesInput, 'restrictedVehicleTypes'>, label: string, show: (v: number | null) => string][] =
  [
    ['maxTripDurationMinutes', 'Maximum trip duration', (v) => `${v} min`],
    ['pickupWindowMinutes', 'Pickup window', (v) => `${v} min`],
    ['minimumBatteryPercent', 'Minimum battery to reserve', (v) => `${v}%`],
    ['hubMinimumOccupancy', 'Minimum vehicles per hub', limit],
    ['hubMaximumOccupancy', 'Maximum vehicles per hub', limit],
    ['availabilityTargetPercent', 'Availability target', (v) => `${v}%`],
    ['depositAmount', 'Deposit', (v) => euros(Number(v) * 100)],
    ['overtimeRatePerMinute', 'Overtime rate per minute', (v) => euros(Number(v) * 100)],
  ]

/** "teamId:typeId" for every restricted pair, so two versions can be compared. */
export const restrictedPairs = (rules: RulesInput) =>
  new Set(rules.restrictedVehicleTypes.flatMap((r) => r.vehicleTypeIds.map((typeId) => `${r.teamId}:${typeId}`)))
