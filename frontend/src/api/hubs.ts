import { request } from './users'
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

export function listHubs(signal?: AbortSignal): Promise<Hub[]> {
  return request('/hubs', { signal })
}

/** The caller's municipality hubs as select options. */
export const useHubs = () => useNamedList(listHubs, 'hubs')
