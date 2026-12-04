import { expect, test, type Page } from '@playwright/test'
import { routeHubs } from './fleet'

const TYPES = [{ id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }]
const BIKE = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  status: 'AVAILABLE',
  hub: { id: 1, name: 'parque-central' },
  type: { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
  municipality: { id: 1, name: 'Aveiro' },
}

// Mimics the vehicle endpoints for one vehicle: PUT updates it, DELETE removes it from the list.
async function mockVehicleApi(page: Page, vehicle = BIKE) {
  let current: typeof BIKE | null = { ...vehicle }
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await routeHubs(page)
  await page.route('**/api/vehicles?*', (route) => {
    const content = current ? [current] : []
    return route.fulfill({ json: { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 } })
  })
  await page.route('**/api/vehicles/7', async (route) => {
    const method = route.request().method()
    if (method === 'PUT') {
      const { uniqueSerial, status } = route.request().postDataJSON()
      current = { ...current!, uniqueSerial, status }
    }
    if (method === 'DELETE') {
      current = null
      return route.fulfill({ status: 204 })
    }
    return route.fulfill({ json: current })
  })
}

test('opens a vehicle from the list, edits it and removes it', async ({ page }) => {
  await mockVehicleApi(page)
  await page.goto('/fleet/vehicles')
  await page.getByRole('link', { name: 'MT-CB-01' }).click()

  await expect(page).toHaveURL(/\/fleet\/vehicles\/7$/)
  await expect(page.getByRole('heading', { level: 1, name: 'MT-CB-01' })).toBeVisible()

  await page.getByLabel(/^Status/).selectOption({ label: 'Maintenance' })
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByText('Changes saved.')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1 }).locator('..').getByText('Maintenance')).toBeVisible()

  await page.getByRole('button', { name: 'Remove vehicle' }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Yes, remove' }).click()

  await expect(page).toHaveURL(/\/fleet\/vehicles$/)
  await expect(page.getByText('No vehicles found.')).toBeVisible()
})

test('locks a vehicle that is on a trip', async ({ page }) => {
  await mockVehicleApi(page, { ...BIKE, status: 'IN_USE' })
  await page.goto('/fleet/vehicles/7')

  await expect(page.getByText("can't be edited until the trip ends")).toBeVisible()
  await expect(page.getByLabel(/^Serial number/)).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Save changes' })).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Remove vehicle' })).toBeDisabled()
})

test('says when the vehicle does not exist', async ({ page }) => {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await page.route('**/api/vehicles/99', (route) => route.fulfill({ status: 404, json: { message: 'Vehicle not found: 99' } }))
  await page.goto('/fleet/vehicles/99')
  await expect(page.getByRole('alert')).toHaveText('This vehicle does not exist or was removed.')
})
