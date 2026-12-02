// TODO: align with the backend DTOs and add GET /vehicles/{id} once the vehicles API exists
export interface Vehicle {
  id: number
  code: string
  name: string
  type: string
  hubName: string
  batteryPercent: number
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
