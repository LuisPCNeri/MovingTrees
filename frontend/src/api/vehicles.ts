import { request } from './users'

// TODO: align with the backend DTOs and add GET /vehicles/{id} once the vehicles API exists
export interface Vehicle {
  id: number
  code: string
  name: string
  type: string
  hubName: string
  /** null until the vehicle reports its battery */
  batteryPercent: number | null
  rangeKm: number
  payloadKg: number
}

export interface ReservationRules {
  maxDurationMinutes: number
  depositCents: number
  overtimeCentsPerMinute: number
  /** the reservation expires if the vehicle is not collected within this time */
  pickupWindowMinutes: number
}

/** a period in which the vehicle is already reserved */
export interface Booking {
  startAt: string
  endAt: string
}

/** GET /vehicles/{id}/availability: the reserved periods within [from, to), in order. */
export async function listBookings(id: string, from: Date, to: Date, signal?: AbortSignal): Promise<Booking[]> {
  const params = new URLSearchParams({ from: from.toISOString(), to: to.toISOString() })
  const res = await request<{ bookedIntervals: Booking[] }>(`/vehicles/${encodeURIComponent(id)}/availability?${params}`, { signal })
  return res.bookedIntervals
}

// Mirrors BookableVehicleResponse
export interface BookableVehicle {
  id: number
  uniqueSerial: string
  batteryPercent: number | null
  hub: { id: number; name: string }
  type: { id: number; name: string; batteryCapacity: number; maxLoad: number; autonomy: number }
}

export interface HubVehiclesQuery {
  hubId: string
  typeId: string
  /** kg, whole number or '' for any */
  minLoad: string
  /** km, whole number or '' for any */
  minAutonomy: string
}

/** GET /hubs/{hubId}/vehicles: the vehicles a field worker can book there now, by serial. */
export function listHubVehicles(query: HubVehiclesQuery, signal?: AbortSignal): Promise<BookableVehicle[]> {
  const { hubId, ...filters } = query
  const params = new URLSearchParams(Object.entries(filters).filter(([, value]) => value !== ''))
  return request(`/hubs/${encodeURIComponent(hubId)}/vehicles?${params}`, { signal })
}

/** The card's view of a bookable vehicle; the backend has no separate model name, so the type names it. */
export const toVehicle = (v: BookableVehicle): Vehicle => ({
  id: v.id,
  code: v.uniqueSerial,
  name: v.type.name,
  type: '',
  hubName: v.hub.name,
  batteryPercent: v.batteryPercent,
  rangeKm: v.type.autonomy,
  payloadKg: v.type.maxLoad,
})
