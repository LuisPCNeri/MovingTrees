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
const TRIPS = [
  trip(4, 'ACTIVE', CENTRAL, '2026-12-13T09:00:00Z', null),
  trip(3, 'PAST', JARDIM, '2026-12-09T09:50:00Z', '2026-12-09T11:15:00Z', 2.5),
  trip(2, 'PAST', CENTRAL, '2026-12-02T08:00:00Z', '2026-12-02T08:40:00Z'),
  trip(1, 'PAST', JARDIM, '2026-11-20T10:00:00Z', '2026-11-20T10:30:00Z'),
]

// Mimics GET /trips (status, hubId, [from, to) overlapping the trip, then pages), GET /trips/{id} and GET /hubs
async function mockTripsApi(page: Page, trips = TRIPS) {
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
  await page.route(/\/api\/trips\/\d+$/, (route) => {
    const id = Number(route.request().url().split('/').at(-1))
    return route.fulfill({ json: { id, durationSeconds: 0, distanceKm: id === 3 ? 4 : 1.5 } })
  })
}
const past = (page: Page) => page.getByRole('region', { name: 'Past trips' }).getByRole('table').getByRole('row')

test('separates the active trip from past ones and narrows the past trips', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-40')
  await mockTripsApi(page)
  await page.goto('/trips')

  await expect(page.getByRole('region', { name: 'In progress' })).toContainText('Urban Cargo 500 · MT-CB-04')
  await expect(page.getByText('3 records')).toBeVisible()
  await expect(past(page).nth(1)).toContainText(
    'MT-CB-03 · Urban Cargo 500Jardim Botânico9 Dec 2026 · 09:501 h 25 min4 km€10.00€2.50€12.50',
  )

  await page.getByLabel('Hub').selectOption({ label: 'Jardim Botânico' })
  await expect(page.getByText('2 records')).toBeVisible()
  await page.getByLabel('From', { exact: true }).fill('2026-12-01')
  await page.getByLabel('To', { exact: true }).fill('2026-12-13')
  await expect(page.getByText('1 records')).toBeVisible()
  await expect(past(page).nth(1)).toContainText('MT-CB-03')
})

test('says so when there are no trips yet', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-40')
  await mockTripsApi(page, [])
  await page.goto('/trips')

  await expect(page.getByText('No trip in progress.')).toBeVisible()
  await expect(page.getByText('No past trips for these filters.')).toBeVisible()
})
