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
}

/** Returned by POST /trips and POST /trips/{id}/end. */
export interface TripDetails {
  id: number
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
