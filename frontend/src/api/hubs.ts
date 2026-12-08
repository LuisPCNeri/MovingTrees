import { json, request } from './users'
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

// Mirrors the GET /hubs/overview items in docs/api.md
export interface HubOverview {
  id: number
  name: string
  municipality: string
  occupancy: number
  /** null when the hub has no lower limit */
  minOccupancy: number | null
  /** null when the hub has no upper limit */
  maxOccupancy: number | null
  activeAlert: { id: number; limitType: 'MINIMUM' | 'MAXIMUM'; raisedAt: string } | null
}

export function getHubsOverview(signal?: AbortSignal): Promise<HubOverview[]> {
  return request('/hubs/overview', { signal })
}

/** Where the vehicle count sits against the hub's range, with the same rules as the backend's OccupancyEvaluator. */
export function occupancyState({ occupancy, minOccupancy, maxOccupancy }: HubOverview): 'below' | 'within' | 'above' {
  if (minOccupancy !== null && occupancy < minOccupancy) return 'below'
  if (maxOccupancy !== null && occupancy > maxOccupancy) return 'above'
  return 'within'
}

export function listHubs(signal?: AbortSignal): Promise<Hub[]> {
  return request('/hubs', { signal })
}

/** The caller's municipality hubs as select options. */
export const useHubs = () => useNamedList(listHubs, 'hubs')
