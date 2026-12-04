import { json, request, type Page } from './users'

// Mirrors VehicleResponse and VehicleStatus in pt.ua.MovingTree
export type VehicleStatus = 'AVAILABLE' | 'RESERVED' | 'IN_USE' | 'MAINTENANCE' | 'OUT_OF_SERVICE'

export const VEHICLE_STATUS_LABELS: Record<VehicleStatus, string> = {
  AVAILABLE: 'Available',
  RESERVED: 'Reserved',
  IN_USE: 'In use',
  MAINTENANCE: 'Maintenance',
  OUT_OF_SERVICE: 'Out of service',
}

export interface FleetVehicle {
  id: number
  uniqueSerial: string
  status: VehicleStatus
  active: boolean
  /** null while the vehicle is not assigned to a hub */
  hub: { id: number; name: string } | null
  type: { id: number; name: string; batteryCapacity: number; maxLoad: number; autonomy: number }
  municipality: { id: number; name: string }
}

/** GET /vehicles query; empty filters are left out of the URL. */
export interface VehicleQuery {
  page: number
  size: number
  status?: VehicleStatus | ''
  typeId?: string
}

export function listVehicles(query: VehicleQuery, signal?: AbortSignal): Promise<Page<FleetVehicle>> {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) if (value !== undefined && value !== '') params.set(key, String(value))
  return request(`/vehicles?${params}`, { signal })
}

export function createVehicle(body: { uniqueSerial: string; vehicleTypeId: number; hubId: number }): Promise<FleetVehicle> {
  return request('/vehicles', json('POST', body))
}

export function getVehicle(id: string, signal?: AbortSignal): Promise<FleetVehicle> {
  return request(`/vehicles/${encodeURIComponent(id)}`, { signal })
}

export function updateVehicle(
  id: number,
  body: { uniqueSerial: string; vehicleTypeId: number; hubId: number; status: VehicleStatus },
): Promise<FleetVehicle> {
  return request(`/vehicles/${id}`, json('PUT', body))
}

export function deleteVehicle(id: number): Promise<void> {
  return request(`/vehicles/${id}`, { method: 'DELETE' })
}

/** GET /fleet/summary: vehicle counts for every status, in enum order (missing ones are 0). */
export function getFleetSummary(signal?: AbortSignal): Promise<{ counts: { status: VehicleStatus; count: number }[] }> {
  return request('/fleet/summary', { signal })
}
