import { json, request } from './users'

/** POST /trips: collects the vehicle of a CONFIRMED reservation within its period; 409 names why it can't start. */
export function startTrip(reservationId: number): Promise<{ id: number }> {
  return request('/trips', json('POST', { reservationId }))
}
