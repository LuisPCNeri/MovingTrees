import { expect, test, type Page } from '@playwright/test'
import { HUBS, routeHubs, TYPES } from './fleet'
import { cover } from './xray'

const bookable = (id: number, uniqueSerial: string, typeIndex: number, hubIndex: number, batteryPercent: number | null) => {
  const { id: typeId, name: typeName, batteryCapacity, maxLoad, autonomy } = TYPES[typeIndex]
  const { id: hubId, name } = HUBS[hubIndex]
  return {
    id,
    uniqueSerial,
    status: 'AVAILABLE',
    available: true,
    batteryPercent,
    hub: { id: hubId, name },
    type: { id: typeId, name: typeName, batteryCapacity, maxLoad, autonomy },
  }
}
// Urban Cargo 500 carries 80 kg for 50 km; City Scooter Pro carries 25 kg for 40 km
const VEHICLES = [
  bookable(1, 'MT-CB-01', 0, 0, 82),
  bookable(2, 'MT-CB-02', 0, 0, null),
  bookable(3, 'MT-SC-01', 1, 0, 64),
  bookable(4, 'MT-SC-02', 1, 1, 90),
]

// Mimics GET /hubs/{hubId}/vehicles: the hub's vehicles that match the type, minimum load and minimum autonomy
async function mockBrowseApi(page: Page) {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await routeHubs(page)
  await page.route(/\/api\/hubs\/\d+\/vehicles/, (route) => {
    const url = new URL(route.request().url())
    const hubId = Number(url.pathname.split('/').at(-2))
    const q = (name: string) => Number(url.searchParams.get(name) ?? 0)
    return route.fulfill({
      json: VEHICLES.filter(
        (v) =>
          v.hub.id === hubId &&
          (!q('typeId') || v.type.id === q('typeId')) &&
          v.type.maxLoad >= q('minLoad') &&
          v.type.autonomy >= q('minAutonomy'),
      ),
    })
  })
}
const cards = (page: Page) => page.getByRole('article')

test('narrows the vehicles by hub, type, load and range', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-35')
  await mockBrowseApi(page)
  await page.goto('/vehicles')

  await expect(page.getByRole('heading', { name: '3 vehicles available' })).toBeVisible()
  await expect(cards(page).filter({ hasText: 'MT-CB-01' })).toContainText('82% battery50 km80 kg')
  await expect(cards(page).filter({ hasText: 'MT-CB-02' })).toContainText('Battery unknown')

  await page.getByLabel('Type').selectOption({ label: 'City Scooter Pro' })
  await expect(cards(page)).toHaveCount(1)
  await expect(cards(page)).toContainText('MT-SC-01')

  await page.getByLabel('Type').selectOption({ label: 'All types' })
  await page.getByLabel(/^Minimum load/).fill('50')
  await expect(cards(page)).toHaveCount(2)
  await expect(cards(page).filter({ hasText: 'MT-SC-01' })).toHaveCount(0)

  await page.getByLabel(/^Minimum range/).fill('60')
  await expect(page.getByText('No vehicles available at this hub match these filters.')).toBeVisible()

  await page.getByLabel(/^Minimum load/).fill('')
  await page.getByLabel(/^Minimum range/).fill('')
  await page.getByLabel('Hub').selectOption({ label: 'Jardim Botânico' })
  await expect(page.getByRole('heading', { name: '1 vehicle available' })).toBeVisible()
  await expect(cards(page)).toContainText('MT-SC-02')
})

test('does not search with a load that is not a whole number', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-35')
  await mockBrowseApi(page)
  await page.goto('/vehicles')
  await expect(cards(page)).toHaveCount(3)

  await page.getByLabel(/^Minimum load/).fill('-5')

  await expect(page.getByText('Enter a whole number, 0 or more.')).toBeVisible()
  await expect(cards(page)).toHaveCount(0)
})

test('opens the reservation of a vehicle from its card', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-35')
  await mockBrowseApi(page)
  await page.goto('/vehicles')

  await page.getByRole('link', { name: 'Reserve MT-SC-01' }).click()

  await expect(page).toHaveURL(/\/vehicles\/3\/reserve$/)
  await expect(page.getByRole('heading', { name: 'Reserve a vehicle' })).toBeVisible()
})

test('shows the error when the vehicles cannot be loaded', async ({ page }) => {
  await mockBrowseApi(page)
  await page.route(/\/api\/hubs\/\d+\/vehicles/, (route) => route.fulfill({ status: 500, json: { message: 'Server error' } }))
  await page.goto('/vehicles')

  await expect(page.getByRole('alert')).toHaveText('Server error')
})
