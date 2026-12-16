import { expect, test, type Page } from '@playwright/test'
import { routeHubs } from './fleet'
import { cover } from './xray'

const TYPES = [{ id: 1, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }]
const EMPTY_PAGE = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

async function mockFleetApi(page: Page) {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await routeHubs(page)
  await page.route('**/api/vehicles?*', (route) => route.fulfill({ json: EMPTY_PAGE }))
}

test('opens the registration form from the vehicle list', async ({ page }) => {
  await mockFleetApi(page)
  await page.goto('/fleet/vehicles')
  await page.getByRole('link', { name: 'New vehicle' }).click()

  await expect(page).toHaveURL(/\/fleet\/vehicles\/new$/)
  await expect(page.getByRole('heading', { name: 'Register vehicle' })).toBeVisible()
  await expect(page.getByLabel(/^Type/).getByRole('option', { name: 'Urban Cargo 500' })).toBeAttached()

  await page.getByRole('link', { name: 'Cancel' }).click()
  await expect(page).toHaveURL(/\/fleet\/vehicles$/)
})

test('lists the missing fields and sends nothing', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
  await mockFleetApi(page)
  const posts: string[] = []
  page.on('request', (r) => r.method() === 'POST' && posts.push(r.url()))
  await page.goto('/fleet/vehicles/new')
  await page.getByLabel(/^Type/).selectOption({ label: 'Urban Cargo 500' })

  await page.getByRole('button', { name: 'Save vehicle' }).click()

  const summary = page.getByRole('alert')
  await expect(summary.getByRole('heading', { name: 'Vehicle not saved' })).toBeVisible()
  await expect(summary.getByRole('listitem')).toHaveText(['Enter the serial number.', 'Choose the hub where the vehicle starts.'])
  await expect(page.getByLabel(/^Serial number/)).toHaveAttribute('aria-invalid', 'true')

  await summary.getByRole('button', { name: 'Correct values' }).click()
  await expect(page.getByLabel(/^Serial number/)).toBeFocused()
  expect(posts).toEqual([])
})
