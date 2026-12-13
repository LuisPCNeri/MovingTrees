import { expect, test, type Page } from '@playwright/test'
import { routeHubs } from './fleet'
import { cover } from './xray'

const CARGO = { id: 1, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50 }
const TRICYCLE = { id: 3, name: 'Cargo Tricycle', batteryCapacity: 900, maxLoad: 150, autonomy: 35 }
const SCOOTER = { id: 2, name: 'City Scooter Pro', batteryCapacity: 300, maxLoad: 25, autonomy: 40 }
const vehicle = (id: number, uniqueSerial: string, type: typeof CARGO, batteryPercent: number, status = 'AVAILABLE') => ({
  id,
  uniqueSerial,
  batteryPercent,
  status,
  hub: { id: 1, name: 'Parque Central' },
  type,
})
// Parque Central: the cargo bike, a cargo bike at 18%, a tricycle in maintenance and a scooter
const FLEET = [
  vehicle(1, 'MT-CB-01', CARGO, 82),
  vehicle(2, 'MT-CB-02', CARGO, 18),
  vehicle(3, 'MT-TR-01', TRICYCLE, 95, 'MAINTENANCE'),
  vehicle(4, 'MT-SC-01', SCOOTER, 70),
]

// Mimics GET /hubs/{id}/vehicles: only bookable vehicles (available, battery at the 25% minimum or more),
// then the type, minimum load and minimum range filters
async function mockBookable(page: Page) {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: [CARGO, SCOOTER, TRICYCLE] }))
  await routeHubs(page)
  await page.route(/\/api\/hubs\/\d+\/vehicles/, (route) => {
    const q = new URL(route.request().url()).searchParams
    const min = (name: string) => Number(q.get(name) ?? 0)
    return route.fulfill({
      json: FLEET.filter(
        (v) =>
          v.status === 'AVAILABLE' &&
          v.batteryPercent >= 25 &&
          (!min('typeId') || v.type.id === min('typeId')) &&
          v.type.maxLoad >= min('minLoad') &&
          v.type.autonomy >= min('minAutonomy'),
      ).map(({ status: _status, ...bookable }) => bookable),
    })
  })
}

// SC-07: Paulo needs 50 kg for 30 km; only the charged cargo bike is offered and he opens it before reserving
test('filtering 50 kg and 30 km shows only the cargo bike, with its details and reserve button', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-35')
  await mockBookable(page)
  await page.goto('/vehicles')

  await page.getByLabel(/^Minimum load/).fill('50')
  await page.getByLabel(/^Minimum range/).fill('30')

  await expect(page.getByRole('heading', { name: '1 vehicle available' })).toBeVisible()
  const cards = page.getByRole('article')
  await expect(cards).toContainText(['MT-CB-01'])
  for (const absent of ['MT-CB-02', 'MT-TR-01', 'MT-SC-01']) await expect(page.getByText(absent)).toHaveCount(0)

  await page.getByRole('link', { name: 'Details of MT-CB-01' }).click()
  await expect(page).toHaveURL(/\/vehicles\/1\?hub=1$/)
  const card = page.getByRole('article', { name: 'Urban Cargo 500' })
  await expect(card).toContainText('Battery82%')
  await expect(card).toContainText('Maximum load80 kg')
  await expect(card).toContainText('Range50 km')
  await page.getByRole('link', { name: 'Reserve MT-CB-01' }).click()
  await expect(page).toHaveURL(/\/vehicles\/1\/reserve$/)
})

test('the 18% cargo bike and the tricycle in maintenance cannot be reserved from their page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-35')
  await mockBookable(page)

  for (const id of [2, 3]) {
    await page.goto(`/vehicles/${id}?hub=1`)
    await expect(page.getByText("This vehicle can't be booked right now.", { exact: false })).toBeVisible()
    await expect(page.getByRole('link', { name: /^Reserve/ })).toHaveCount(0)
  }
})
