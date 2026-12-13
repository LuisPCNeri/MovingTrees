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
  /** what blocks booking it right now; empty when nothing does */
  unavailableReasons: UnavailableReason[]
}

export type UnavailableReason = 'OPEN_MAINTENANCE_TICKET' | 'INSUFFICIENT_BATTERY' | 'ACTIVE_FAULT'

/** The filters and page a vehicle list shows. */
export interface VehicleListQuery {
  hubId: string
  typeId: string
  status: VehicleStatus | ''
  page: number
}
export const ALL_VEHICLES: VehicleListQuery = { hubId: '', typeId: '', status: '', page: 0 }

/** GET /vehicles query; empty filters are left out of the URL. */
export interface VehicleQuery {
  page: number
  size: number
  status?: VehicleStatus | ''
  typeId?: string
  hubId?: string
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
export function getFleetSummary(hubId: string, signal?: AbortSignal): Promise<{ counts: { status: VehicleStatus; count: number }[] }> {
  // URLSearchParams encodes the value, so a hub id from the page can only ever be a query value
  const query = hubId ? `?${new URLSearchParams({ hubId })}` : ''
  return request(`/fleet/summary${query}`, { signal })
}

/** PATCH /vehicles/{id}/activation: the flag that hides a vehicle from bookings, apart from its status. */
export function setVehicleActive(id: number, active: boolean): Promise<FleetVehicle> {
  return request(`/vehicles/${id}/activation`, json('PATCH', { active }))
}

export interface StatusChange {
  id: number
  /** null for the first event, when the vehicle was registered */
  fromStatus: VehicleStatus | null
  toStatus: VehicleStatus
  reason: string
  occurredAt: string
}

/** GET /vehicles/{id}/status-history: lifecycle status changes, oldest first. */
export function listStatusHistory(id: number, page: number, signal?: AbortSignal): Promise<Page<StatusChange>> {
  return request(`/vehicles/${id}/status-history?page=${page}&size=20`, { signal })
}
