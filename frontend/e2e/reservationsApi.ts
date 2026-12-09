import type { Page, Route } from '@playwright/test'
import { CENTRAL, mockHubsApi, vehicle } from './hubsApi'
import { routePaged } from './paged'

type Vehicle = ReturnType<typeof vehicle>
export const BOOKED_AT = '2026-12-09T08:30:00Z'
export const PICKUP_DEADLINE = '2026-12-09T10:00:00Z'
export const CANCELLED_AT = '2026-12-09T09:10:00Z'

export const reservation = (id: number, v: Vehicle, status: string) => ({
  id,
  status,
  vehicleId: v.id,
  vehicleName: v.type.name,
  vehicleCode: v.uniqueSerial,
  hubName: v.hub.name,
  startAt: '2026-12-09T09:45:00Z',
  endAt: '2026-12-09T11:45:00Z',
  pickupDeadline: PICKUP_DEADLINE,
  createdAt: BOOKED_AT,
})
type Reservation = ReturnType<typeof reservation>

/** The card of the reservation for this vehicle code on /reservations. */
export const card = (page: Page, code: string) => page.getByRole('article', { name: new RegExp(code) })

const page20 = <T>(content: T[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })
const idIn = (route: Route, fromEnd: number) => Number(new URL(route.request().url()).pathname.split('/').at(fromEnd))

/**
 * Mimics the reservation endpoints over reservations kept in memory. Like the backend, cancelling frees the
 * reserved vehicle and adds a CANCELLED history event, and is refused with 409 once the reservation is no longer
 * CONFIRMED. Every reservation starts its history CONFIRMED; one that already moved on changed at the pickup deadline.
 */
export async function mockReservationsApi(page: Page, vehicles: Vehicle[], reservations: Reservation[]) {
  const history = new Map(
    reservations.map((r) => [
      r.id,
      [
        { status: 'CONFIRMED', occurredAt: BOOKED_AT },
        ...(r.status === 'CONFIRMED' ? [] : [{ status: r.status, occurredAt: PICKUP_DEADLINE }]),
      ],
    ]),
  )
  await mockHubsApi(page, [CENTRAL], vehicles)
  await routePaged(page, '**/api/reservations?*', reservations, (r, q) => !q.get('status') || r.status === q.get('status'))
  await page.route(/\/api\/reservations\/\d+$/, (route) => {
    const found = reservations.find((r) => r.id === idIn(route, -1))
    return found ? route.fulfill({ json: found }) : route.fulfill({ status: 404, json: { message: 'Reservation not found' } })
  })
  await page.route(/\/api\/reservations\/\d+\/history\?/, (route) =>
    route.fulfill({ json: page20(history.get(idIn(route, -2))!.map((event, i) => ({ id: i + 1, ...event }))) }),
  )
  await page.route(/\/api\/reservations\/\d+\/cancel$/, (route) => {
    const r = reservations.find((r) => r.id === idIn(route, -2))!
    if (r.status !== 'CONFIRMED')
      return route.fulfill({ status: 409, json: { message: 'Reservation cannot be cancelled', fieldErrors: {} } })
    r.status = 'CANCELLED'
    history.get(r.id)!.push({ status: 'CANCELLED', occurredAt: CANCELLED_AT })
    vehicles.find((v) => v.id === r.vehicleId)!.status = 'AVAILABLE'
    return route.fulfill({ json: r })
  })
}
