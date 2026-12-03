import { request } from './users'

// Mirrors VehicleTypeResponse in pt.ua.MovingTree.dtos
export interface VehicleType {
  id: number
  name: string
  /** Wh */
  batteryCapacity: number
  /** kg */
  maxLoad: number
  /** km */
  autonomy: number
  municipalityId: number
}

export function listVehicleTypes(signal?: AbortSignal): Promise<VehicleType[]> {
  return request('/vehicle-types', { signal })
}
