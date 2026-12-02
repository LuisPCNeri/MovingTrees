import { request, type Page } from './users'

// Mirrors VehicleResponse and VehicleStatus in pt.ua.MovingTree
export type VehicleStatus = 'AVAILABLE' | 'RESERVED' | 'IN_USE' | 'MAINTENANCE' | 'OUT_OF_SERVICE'

export interface FleetVehicle {
  id: number
  uniqueSerial: string
  status: VehicleStatus
  /** name holds the hub code */
  hub: { id: number; name: string }
  type: { id: number; name: string; batteryCapacity: number; maxLoad: number; autonomy: number }
  municipality: { id: number; name: string }
}

export function listVehicles(query: { page: number; size: number }, signal?: AbortSignal): Promise<Page<FleetVehicle>> {
  return request(`/vehicles?${new URLSearchParams({ page: String(query.page), size: String(query.size) })}`, { signal })
}
