import { request, type Page } from './users'

export type ReservationStatus = 'CONFIRMED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED' | 'EXPIRED'

export const RESERVATION_LABELS: Record<ReservationStatus, string> = {
  CONFIRMED: 'Confirmed',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
}

// Mirrors ReservationResponse in docs/api.md (only the fields the pages use)
export interface Reservation {
  id: number
  status: ReservationStatus
  vehicleName: string
  vehicleCode: string
  hubName: string
  startAt: string
  endAt: string
  /** the reservation expires if the vehicle is not collected by then */
  pickupDeadline: string
  createdAt: string
}

/** What happened to a reservation that is no longer waiting to be collected. */
export const RESERVATION_OUTCOMES: Partial<Record<ReservationStatus, string>> = {
  IN_PROGRESS: 'The vehicle was collected and the trip is under way.',
  COMPLETED: 'The trip ended and the vehicle was returned.',
  CANCELLED: 'This reservation was cancelled.',
  EXPIRED: 'Reservation released because it was not collected.',
}

/** One status the reservation went through; the last one is its current status. */
export interface ReservationStatusChange {
  id: number
  status: ReservationStatus
  occurredAt: string
}

export function getReservation(id: string, signal?: AbortSignal): Promise<Reservation> {
  return request(`/reservations/${encodeURIComponent(id)}`, { signal })
}

/** GET /reservations/{id}/history: status changes, oldest first. */
export function listReservationHistory(id: number, page: number, signal?: AbortSignal): Promise<Page<ReservationStatusChange>> {
  return request(`/reservations/${id}/history?page=${page}&size=20`, { signal })
}

/** The caller's reservations, newest start first, optionally with one status. */
export function listReservations(
  query: { status: ReservationStatus | ''; page: number },
  signal?: AbortSignal,
): Promise<Page<Reservation>> {
  const params = new URLSearchParams({ page: String(query.page), size: '20' })
  if (query.status) params.set('status', query.status)
  return request(`/reservations?${params}`, { signal })
}

/** Only a CONFIRMED reservation can be cancelled; the backend answers 409 once the trip started or it ended. */
export function cancelReservation(id: number): Promise<Reservation> {
  return request(`/reservations/${id}/cancel`, { method: 'POST' })
}
