import { expect, test, type Page } from '@playwright/test'
import { HUBS } from './fleet'
import { routePaged } from './paged'
import { cover } from './xray'

const [CENTRAL, JARDIM] = HUBS
const trip = (id: number, status: string, hub: (typeof HUBS)[number], startAt: string, endAt: string | null, overtime = 0) => ({
  id,
  status,
  vehicleId: id,
  vehicleName: 'Urban Cargo 500',
  vehicleCode: `MT-CB-0${id}`,
  hubId: hub.id,
  hubName: hub.name,
  startAt,
  endAt,
  depositCharge: 10,
  overtimeCharge: overtime,
  totalCharge: 10 + overtime,
})
// SC-12: Paulo has one active trip and three closed ones on different dates and hubs; #2 ran into overtime
const TRIPS = [
  trip(4, 'ACTIVE', CENTRAL, '2026-12-13T09:00:00Z', null),
  trip(3, 'PAST', JARDIM, '2026-12-10T09:00:00Z', '2026-12-10T09:40:00Z'),
  trip(2, 'PAST', CENTRAL, '2026-12-09T09:50:00Z', '2026-12-09T12:15:00Z', 7.25),
  trip(1, 'PAST', CENTRAL, '2026-11-20T10:00:00Z', '2026-11-20T10:30:00Z'),
]

// Mimics GET /trips (status, hubId, [from, to) overlapping the trip, then pages), GET /trips/{id}, its charges and GET /hubs
async function mockTripsApi(page: Page, trips = TRIPS) {
  await page.clock.setFixedTime(new Date('2026-12-13T12:00:00Z'))
  await page.route('**/api/hubs', (route) => route.fulfill({ json: HUBS }))
  await routePaged(
    page,
    '**/api/trips?*',
    trips,
    (t, q) =>
      (!q.get('status') || t.status === q.get('status')) &&
      (!q.get('hubId') || t.hubId === Number(q.get('hubId'))) &&
      (!q.get('from') || Date.parse(t.endAt ?? '9999-01-01') > Date.parse(q.get('from')!)) &&
      (!q.get('to') || Date.parse(t.startAt) < Date.parse(q.get('to')!)),
  )
  await page.route(/\/api\/trips\/\d+(\/charges)?$/, (route) => {
    const [, id, charges] = new URL(route.request().url()).pathname.match(/\/trips\/(\d+)(\/charges)?/)!
    const t = trips.find((x) => x.id === Number(id))!
    if (charges)
      return route.fulfill({ json: { tripId: t.id, deposit: t.depositCharge, overtime: t.overtimeCharge, total: t.totalCharge } })
    return route.fulfill({
      json: {
        id: t.id,
        status: t.status,
        reservationId: 40 + t.id,
        vehicleId: t.vehicleId,
        vehicleCode: t.vehicleCode,
        userId: 8,
        originHubId: t.hubId,
        endHubId: t.endAt ? t.hubId : null,
        startedAt: t.startAt,
        endedAt: t.endAt,
        durationSeconds: t.endAt ? (Date.parse(t.endAt) - Date.parse(t.startAt)) / 1000 : 0,
        distanceKm: t.id === 2 ? 4 : 1.5,
      },
    })
  })
}
const past = (page: Page) => page.getByRole('region', { name: 'Past trips' }).getByRole('table').getByRole('row')

// SC-12: Paulo reviews his trips, narrows them to last week at Parque Central and opens the one with overtime
test('filters last week at Parque Central and opens the overtime trip', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-40')
  await mockTripsApi(page)
  await page.goto('/trips')

  await expect(page.getByRole('region', { name: 'In progress' })).toContainText('Urban Cargo 500 · MT-CB-04')
  await expect(page.getByText('3 records')).toBeVisible()
  await expect(past(page).nth(2)).toContainText('MT-CB-02 · Urban Cargo 500Parque Central9 Dec 2026 · 09:502 h 25 min4 km€10.00€7.25€17.25')

  await page.getByLabel('Hub').selectOption({ label: 'Parque Central' })
  await page.getByLabel('From', { exact: true }).fill('2026-12-06')
  await page.getByLabel('To', { exact: true }).fill('2026-12-13')
  await expect(page.getByText('1 records')).toBeVisible()

  await past(page).nth(1).getByRole('link', { name: 'MT-CB-02' }).click()
  await expect(page).toHaveURL(/\/trips\/2$/)
  const charges = page.getByRole('region', { name: 'Charges' })
  await expect(charges.getByRole('term')).toHaveText(['Deposit', 'Overtime', 'Total'])
  await expect(charges.getByRole('definition')).toHaveText(['€10.00', '€7.25', '€17.25'])
  await expect(page.getByRole('article')).toContainText('Parque Central')
})

test('says so when there are no trips yet', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-40')
  await mockTripsApi(page, [])
  await page.goto('/trips')

  await expect(page.getByText('No trip in progress.')).toBeVisible()
  await expect(page.getByText('No past trips for these filters.')).toBeVisible()
})
