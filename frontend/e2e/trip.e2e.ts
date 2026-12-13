import { expect, test, type BrowserContext, type Page } from '@playwright/test'
import { HUBS, TYPES } from './fleet'
import { cover } from './xray'

const [CENTRAL, JARDIM] = HUBS
// listed by GET /hubs but refused by POST /trips/{id}/end, as the backend does for a hub outside the municipality
const OUTSIDE = { ...JARDIM, id: 3, name: 'Cais do Paraíso' }
const STARTED_AT = '2026-12-09T09:50:00Z'
const ENDED_AT = '2026-12-09T10:15:00Z'
type Bike = { status: string; available: boolean; hub: { id: number; name: string }; uniqueSerial: string }

const { municipalityId, ...type } = TYPES[0]

/**
 * Mimics GET /trips, POST /trips/{id}/end and the vehicle browsing endpoints over one trip and its vehicle kept in
 * memory; every browser context it is attached to (each worker's session) sees the same backend.
 */
function tripBackend() {
  const bike = { id: 7, uniqueSerial: 'MT-CB-01', status: 'IN_USE', available: false, batteryPercent: 70, hub: CENTRAL, type }
  let open = true
  return (context: BrowserContext) =>
    routeTripApi(
      context,
      bike,
      () => open,
      () => (open = false),
    )
}

async function routeTripApi(context: BrowserContext, bike: Bike, isOpen: () => boolean, close: () => void) {
  await context.route('**/api/hubs', (route) => route.fulfill({ json: [CENTRAL, JARDIM, OUTSIDE] }))
  await context.route('**/api/vehicle-types', (route) => route.fulfill({ json: [{ ...type, municipalityId }] }))
  await context.route('**/api/trips?status=ACTIVE&size=1', (route) => {
    const trip = { id: 9, status: 'ACTIVE', vehicleId: 7, vehicleName: type.name, vehicleCode: bike.uniqueSerial, hubId: 1 }
    const content = isOpen() ? [{ ...trip, hubName: CENTRAL.name, startAt: STARTED_AT }] : []
    return route.fulfill({ json: { content, page: 0, size: 1, totalElements: content.length, totalPages: 1 } })
  })
  await context.route('**/api/trips/9/end', (route) => {
    const hub = [CENTRAL, JARDIM].find((h) => h.id === route.request().postDataJSON().hubId)
    if (!hub) return route.fulfill({ status: 404, json: { message: `Hub not found: ${OUTSIDE.id}` } })
    close()
    Object.assign(bike, { status: 'AVAILABLE', available: true, hub: { id: hub.id, name: hub.name } })
    return route.fulfill({
      json: { id: 9, endHubId: hub.id, startedAt: STARTED_AT, endedAt: ENDED_AT, durationSeconds: 1500, distanceKm: 4 },
    })
  })
  await context.route(/\/api\/hubs\/\d+\/vehicles/, (route) => {
    const hubId = Number(new URL(route.request().url()).pathname.split('/').at(-2))
    return route.fulfill({ json: bike.available && bike.hub.id === hubId ? [bike] : [] })
  })
}

let attach: ReturnType<typeof tripBackend>
test.beforeEach(async ({ page }) => {
  attach = tripBackend()
  await page.clock.setFixedTime(new Date('2026-12-09T10:14:00Z'))
  await attach(page.context())
  await page.goto('/trips/active')
})

const endAt = async (page: Page, hub: string) => {
  await page.getByLabel('Destination hub').selectOption({ label: hub })
  await page.getByRole('button', { name: 'End trip' }).click()
}

// SC-11: Paulo rides MT-CB-01 4 km from Parque Central to Jardim Botânico and another worker finds it there
test('ends a 4 km trip at Jardim Botânico and another worker sees the vehicle there', async ({ page, browser }, testInfo) => {
  cover(testInfo, 'MT-39')
  await expect(page.getByRole('heading', { name: 'Urban Cargo 500' })).toBeVisible()
  await expect(page.getByRole('timer', { name: 'Trip duration' })).toHaveText('24:00')
  await expect(page.getByRole('article')).toContainText('Origin hubParque Central')

  await endAt(page, 'Jardim Botânico')

  await expect(page.getByRole('heading', { name: 'Trip ended' })).toBeVisible()
  await expect(page.getByRole('status')).toHaveText('The vehicle was left at Jardim Botânico.')
  await expect(page.getByRole('article')).toContainText('Duration25 min')
  await expect(page.getByRole('article')).toContainText('Distance4 km')

  const other = await browser.newContext()
  await attach(other)
  const worker = await other.newPage()
  await worker.goto('/vehicles')
  await worker.getByLabel('Hub').selectOption({ label: 'Jardim Botânico' })
  await expect(worker.getByRole('heading', { name: '1 vehicle available' })).toBeVisible()
  await expect(worker.getByRole('article')).toContainText('MT-CB-01')
  await other.close()
})

test('refuses to end the trip outside an authorized hub and keeps it open', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-39')
  await endAt(page, 'Cais do Paraíso')

  await expect(page.getByRole('alert')).toHaveText('Trip not ended: Cais do Paraíso is not an authorized hub.')
  await page.reload()
  await expect(page.getByRole('timer', { name: 'Trip duration' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'End trip' })).toBeEnabled()
})
