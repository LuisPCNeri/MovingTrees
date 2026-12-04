import { json, request } from './users'
import type { FleetVehicle } from './fleetVehicles'
import { useNamedList } from './useNamedList'

// Mirrors the GET /hubs items in docs/api.md
export interface Hub {
  id: number
  name: string
  latitude: number
  longitude: number
  /** the hub sits in a park or garden */
  greenSpace: boolean
  /** vehicles currently assigned to the hub */
  occupancy: number
}

export type HubFields = Pick<Hub, 'name' | 'latitude' | 'longitude' | 'greenSpace'>

export function createHub(body: HubFields): Promise<Hub> {
  return request('/hubs', json('POST', body))
}

export interface HubDetails extends Hub {
  municipality: string
  vehicles: FleetVehicle[]
}

export function getHub(id: string, signal?: AbortSignal): Promise<HubDetails> {
  return request(`/hubs/${id}`, { signal })
}

export function transferVehicle(vehicleId: number, targetHubId: number): Promise<FleetVehicle> {
  return request(`/vehicles/${vehicleId}/transfer`, json('POST', { targetHubId }))
}

export function listHubs(signal?: AbortSignal): Promise<Hub[]> {
  return request('/hubs', { signal })
}

/** The caller's municipality hubs as select options. */
export const useHubs = () => useNamedList(listHubs, 'hubs')
