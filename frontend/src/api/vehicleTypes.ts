import { json, request } from './users'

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

export type VehicleTypeFields = Pick<VehicleType, 'name' | 'batteryCapacity' | 'maxLoad' | 'autonomy'>

export function createVehicleType(body: VehicleTypeFields): Promise<VehicleType> {
  return request('/vehicle-types', json('POST', body))
}

export function updateVehicleType(id: number, body: VehicleTypeFields): Promise<VehicleType> {
  return request(`/vehicle-types/${id}`, json('PUT', body))
}

export function deleteVehicleType(id: number): Promise<void> {
  return request(`/vehicle-types/${id}`, { method: 'DELETE' })
}
