import { expect, test, type Page } from '@playwright/test'

const STATUSES = ['AVAILABLE', 'RESERVED', 'IN_USE', 'MAINTENANCE', 'OUT_OF_SERVICE']
const TYPES = [
  { id: 1, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 },
  { id: 2, name: 'City Scooter Pro', batteryCapacity: 300, maxLoad: 25, autonomy: 40, municipalityId: 1 },
]
// 25 vehicles so the table (20 per page) has a second page
const VEHICLES = Array.from({ length: 25 }, (_, i) => {
  const { municipalityId, ...type } = TYPES[i % 2]
  return {
    id: i + 1,
    uniqueSerial: `MT-${String(i + 1).padStart(3, '0')}`,
    status: STATUSES[i % STATUSES.length],
    hub: { id: 1, name: 'parque-central' },
    type,
    municipality: { id: municipalityId, name: 'Aveiro' },
  }
})

// Mimics GET /vehicles: filters by status and typeId, then pages the result.
async function mockFleetApi(page: Page) {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await page.route('**/api/vehicles?*', (route) => {
    const q = new URL(route.request().url()).searchParams
    const matches = VEHICLES.filter(
      (v) => (!q.get('status') || v.status === q.get('status')) && (!q.get('typeId') || v.type.id === Number(q.get('typeId'))),
    )
    const size = Number(q.get('size') ?? 20)
    const number = Number(q.get('page') ?? 0)
    return route.fulfill({
      json: {
        content: matches.slice(number * size, (number + 1) * size),
        page: number,
        size,
        totalElements: matches.length,
        totalPages: Math.ceil(matches.length / size),
      },
    })
  })
}

const rows = (page: Page) => page.getByRole('table').locator('tbody tr')

test('filters the vehicles by status and type', async ({ page }) => {
  await mockFleetApi(page)
  await page.goto('/fleet/vehicles')
  await expect(rows(page)).toHaveCount(20)

  await page.getByLabel('Status').selectOption({ label: 'Maintenance' })
  await expect(page.getByText('5 records')).toBeVisible()
  for (const status of await rows(page).locator('td:nth-child(5)').allTextContents()) expect(status).toBe('Maintenance')

  await page.getByLabel('Type').selectOption({ label: 'City Scooter Pro' })
  await expect(page.getByText('3 records')).toBeVisible()
  for (const type of await rows(page).locator('td:nth-child(2)').allTextContents()) expect(type).toBe('City Scooter Pro')
})

test('pages through the vehicles', async ({ page }) => {
  await mockFleetApi(page)
  await page.goto('/fleet/vehicles')
  await expect(page.getByText('Showing 1–20 of 25')).toBeVisible()

  await page.getByRole('button', { name: 'Next page' }).click()
  await expect(page.getByText('Showing 21–25 of 25')).toBeVisible()
  await expect(rows(page).first()).toContainText('MT-021')
  await expect(page.getByRole('button', { name: 'Next page' })).toBeDisabled()
})

test('sends a user who is not a fleet operator away from the vehicles page', async ({ page }) => {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden', fieldErrors: {} } }))
  await page.route('**/api/vehicles?*', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden', fieldErrors: {} } }))
  await page.goto('/fleet/vehicles')
  await expect(page).toHaveURL(/\/forbidden$/)
})
