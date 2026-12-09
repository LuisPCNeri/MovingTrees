import { expect, test, type Page } from '@playwright/test'
import { CENTRAL, mockHubsApi, vehicle } from './hubsApi'
import { routePaged } from './paged'
import { cover } from './xray'

type Vehicle = ReturnType<typeof vehicle>
const reservation = (id: number, v: Vehicle, status: string) => ({
  id,
  status,
  vehicleId: v.id,
  vehicleName: v.type.name,
  vehicleCode: v.uniqueSerial,
  hubName: v.hub.name,
  startAt: '2026-12-09T09:45:00Z',
  endAt: '2026-12-09T11:45:00Z',
  pickupDeadline: '2026-12-09T10:00:00Z',
  createdAt: '2026-12-09T08:30:00Z',
})

// SC-10 with the API mocked in memory: like the backend, cancelling frees the reserved vehicle and
// is refused with 409 once the reservation is no longer CONFIRMED.
async function mockReservationsApi(page: Page, vehicles: Vehicle[], reservations: ReturnType<typeof reservation>[]) {
  await mockHubsApi(page, [CENTRAL], vehicles)
  await routePaged(page, '**/api/reservations?*', reservations, (r, q) => !q.get('status') || r.status === q.get('status'))
  await page.route(/\/api\/reservations\/\d+\/cancel$/, (route) => {
    const id = Number(new URL(route.request().url()).pathname.split('/').at(-2))
    const r = reservations.find((r) => r.id === id)!
    if (r.status !== 'CONFIRMED')
      return route.fulfill({ status: 409, json: { message: 'Reservation cannot be cancelled', fieldErrors: {} } })
    r.status = 'CANCELLED'
    vehicles.find((v) => v.id === r.vehicleId)!.status = 'AVAILABLE'
    return route.fulfill({ json: r })
  })
}
const card = (page: Page, code: string) => page.getByRole('article', { name: new RegExp(code) })

test('cancelling a reservation frees the vehicle', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'RESERVED')
  await mockReservationsApi(page, [bike], [reservation(42, bike, 'CONFIRMED')])
  await page.goto('/reservations')

  const reserved = card(page, 'MT-CB-01')
  await reserved.getByRole('button', { name: 'Cancel reservation' }).click()
  await reserved.getByRole('button', { name: 'Yes, cancel it' }).click()
  await expect(reserved).toContainText('This reservation was cancelled.')
  await expect(reserved.getByRole('button', { name: 'Cancel reservation' })).toBeHidden()

  await page.goto('/hubs/1')
  await expect(page.getByRole('table').getByRole('row', { name: /MT-CB-01/ })).toContainText('Available')
})

test('an expired reservation shows as expired and cannot be cancelled', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'AVAILABLE')
  const scooter = vehicle(8, 'MT-CB-02', 'RESERVED')
  await mockReservationsApi(page, [bike, scooter], [reservation(42, bike, 'EXPIRED'), reservation(43, scooter, 'CONFIRMED')])
  await page.goto('/reservations')

  await page.getByLabel('Status').selectOption({ label: 'Expired' })
  await expect(card(page, 'MT-CB-02')).toBeHidden()
  const expired = card(page, 'MT-CB-01')
  await expect(expired).toContainText('Expired')
  await expect(expired).toContainText('Reservation released because it was not collected.')
  await expect(expired.getByRole('button', { name: 'Cancel reservation' })).toBeHidden()
})

test('a started trip cannot be cancelled', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'IN_USE')
  const scooter = vehicle(8, 'MT-CB-02', 'RESERVED')
  const reservations = [reservation(42, bike, 'IN_PROGRESS'), reservation(43, scooter, 'CONFIRMED')]
  await mockReservationsApi(page, [bike, scooter], reservations)
  await page.goto('/reservations')
  await expect(card(page, 'MT-CB-01')).toContainText('In progress')
  await expect(card(page, 'MT-CB-01').getByRole('button', { name: 'Cancel reservation' })).toBeHidden()

  // the worker collects MT-CB-02 while this page is still showing it as confirmed
  reservations[1].status = 'IN_PROGRESS'
  const stale = card(page, 'MT-CB-02')
  await stale.getByRole('button', { name: 'Cancel reservation' }).click()
  await stale.getByRole('button', { name: 'Yes, cancel it' }).click()
  await expect(stale.getByRole('alert')).toHaveText('This reservation can no longer be cancelled: the trip already started or ended.')

  await page.reload()
  await expect(card(page, 'MT-CB-02')).toContainText('In progress')
})
