import { json, request, type Page } from './users'

/** GET /trips list item; while ACTIVE the hub is the origin hub. */
export interface Trip {
  id: number
  status: 'ACTIVE' | 'PAST'
  vehicleId: number
  vehicleName: string
  vehicleCode: string
  hubId: number
  hubName: string
  startAt: string
  /** null while active */
  endAt: string | null
  /** EUR */
  depositCharge: number
  overtimeCharge: number
  totalCharge: number
}

/** Returned by GET /trips/{id}, POST /trips and POST /trips/{id}/end. */
export interface TripDetails {
  id: number
  status: 'ACTIVE' | 'PAST'
  vehicleId: number
  vehicleCode: string
  originHubId: number
  endHubId: number | null
  startedAt: string
  endedAt: string | null
  durationSeconds: number
  distanceKm: number | null
}

/** POST /trips: collects the vehicle of a CONFIRMED reservation within its period; 409 names why it can't start. */
export function startTrip(reservationId: number): Promise<TripDetails> {
  return request('/trips', json('POST', { reservationId }))
}

/** The caller's open trip is the only item; an empty page means there is none. */
export function listActiveTrips(signal?: AbortSignal): Promise<Page<Trip>> {
  return request('/trips?status=ACTIVE&size=1', { signal })
}

/** POST /trips/{id}/end: closes the trip at a hub of the caller's municipality and leaves the vehicle there. */
export function endTrip(id: number, hubId: number): Promise<TripDetails> {
  return request(`/trips/${id}/end`, json('POST', { hubId }))
}

export interface TripQuery {
  hubId: string
  /** ISO instants; `from` inclusive, `to` exclusive */
  from: string
  to: string
  page: number
}

/** The caller's past trips, newest first, optionally for a hub and period. */
export function listPastTrips(query: TripQuery, signal?: AbortSignal): Promise<Page<Trip>> {
  const params = new URLSearchParams({ status: 'PAST', page: String(query.page), size: '20' })
  for (const key of ['hubId', 'from', 'to'] as const) if (query[key]) params.set(key, query[key])
  return request(`/trips?${params}`, { signal })
}

/** GET /trips/{id}: duration and distance, which the list does not carry. */
export function getTrip(id: number | string, signal?: AbortSignal): Promise<TripDetails> {
  return request(`/trips/${id}`, { signal })
}

/** GET /trips/{id}/charges, in EUR; zeros when nothing was charged. */
export interface TripCharges {
  tripId: number
  deposit: number
  overtime: number
  total: number
}

export function getTripCharges(id: string, signal?: AbortSignal): Promise<TripCharges> {
  return request(`/trips/${id}/charges`, { signal })
}
