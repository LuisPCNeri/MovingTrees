// TODO: align with the backend DTO and add GET /reservations/{id} once the reservations API exists
export type ReservationStatus = 'CONFIRMED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED' | 'EXPIRED'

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
