import { expect, test, type Page } from '@playwright/test'
import { routeHubs } from './fleet'
import { routePaged } from './paged'
import { cover } from './xray'

const TYPES = [{ id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }]
const BIKE = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  status: 'AVAILABLE',
  active: true,
  hub: { id: 1, name: 'parque-central' },
  type: { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
  municipality: { id: 1, name: 'Aveiro' },
  unavailableReasons: [],
}

// Mimics the vehicle endpoints for one vehicle: PUT updates it and records a status change, PATCH activation
// toggles it (activating fails while `blocker` is set) and DELETE removes it from the list.
async function mockVehicleApi(page: Page, vehicle = BIKE, blocker?: string) {
  let current: typeof BIKE | null = { ...vehicle }
  const history = [
    {
      id: 1,
      fromStatus: null as string | null,
      toStatus: vehicle.status,
      reason: 'Vehicle registered',
      occurredAt: '2026-11-22T08:00:00Z',
    },
  ]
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
      if (status !== current!.status)
        history.push({
          id: history.length + 1,
          fromStatus: current!.status,
          toStatus: status,
          reason: 'Changed by operator',
          occurredAt: '2026-11-22T10:30:00Z',
        })
      current = { ...current!, uniqueSerial, status }
    }
    if (method === 'DELETE') {
      current = null
      return route.fulfill({ status: 204 })
    }
    return route.fulfill({ json: current })
  })
  await page.route('**/api/vehicles/7/activation', (route) => {
    const { active } = route.request().postDataJSON()
    if (active && blocker) return route.fulfill({ status: 409, json: { message: blocker, fieldErrors: {} } })
    current = { ...current!, active }
    return route.fulfill({ json: current })
  })
  await page.route('**/api/vehicles/7/status-history?*', (route) =>
    route.fulfill({ json: { content: history, page: 0, size: 20, totalElements: history.length, totalPages: 1 } }),
  )
}

test('opens a vehicle from the list, edits it and removes it', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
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
  await expect(page.getByRole('button', { name: 'Deactivate vehicle' })).toBeDisabled()
})

test('says when the vehicle does not exist', async ({ page }) => {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await page.route('**/api/vehicles/99', (route) => route.fulfill({ status: 404, json: { message: 'Vehicle not found: 99' } }))
  await page.goto('/fleet/vehicles/99')
  await expect(page.getByRole('alert')).toHaveText('This vehicle does not exist or was removed.')
})

test('deactivates a vehicle and activates it again', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-32')
  await mockVehicleApi(page)
  await page.goto('/fleet/vehicles/7')

  await page.getByRole('button', { name: 'Deactivate vehicle' }).click()
  await expect(page.getByText('Vehicle deactivated.')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1 }).locator('..').getByText('Deactivated')).toBeVisible()

  await page.getByRole('button', { name: 'Activate vehicle' }).click()
  await expect(page.getByText('Vehicle activated.')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1 }).locator('..').getByText('Deactivated')).toBeHidden()
})

test('explains why a deactivated vehicle cannot be activated', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-32')
  await mockVehicleApi(page, { ...BIKE, active: false }, 'Vehicle has an open maintenance ticket')
  await page.goto('/fleet/vehicles/7')

  await page.getByRole('button', { name: 'Activate vehicle' }).click()

  await expect(page.getByRole('alert')).toHaveText('Vehicle has an open maintenance ticket')
  await expect(page.getByRole('button', { name: 'Activate vehicle' })).toBeEnabled()
})

test('shows a status change in the history', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-32')
  await mockVehicleApi(page)
  await page.goto('/fleet/vehicles/7')
  await page.getByLabel(/^Status/).selectOption({ label: 'Maintenance' })
  await page.getByRole('button', { name: 'Save changes' }).click()
  await expect(page.getByText('Changes saved.')).toBeVisible()

  await page.getByRole('tab', { name: 'Status history' }).click()

  const changes = page.getByRole('tabpanel').getByRole('listitem')
  await expect(changes).toHaveCount(2)
  await expect(changes.first()).toContainText('Vehicle registered')
  await expect(changes.last()).toContainText('AvailableMaintenanceChanged by operator')
})

test.describe('maintenance tab', () => {
  const ticket = (id: number, vehicleId: number, type: string, status: string) => ({
    id,
    vehicleId,
    vehicleSerial: vehicleId === 7 ? 'MT-CB-01' : 'MT-SC-02',
    type,
    severity: 'HIGH',
    deadline: '2026-11-22T16:00:00Z',
    assigneeId: null,
    status,
    source: 'MANUAL',
    createdAt: '2026-11-22T08:00:00Z',
    closedAt: null,
  })
  // GET /tickets filtered by vehicleId, like the backend
  const routeTickets = (page: Page, tickets: ReturnType<typeof ticket>[]) =>
    routePaged(page, '**/api/tickets?*', tickets, (t, q) => !q.get('vehicleId') || t.vehicleId === Number(q.get('vehicleId')))

  test("lists the vehicle's tickets and opens one", async ({ page }, testInfo) => {
    cover(testInfo, 'MT-46')
    await mockVehicleApi(page)
    await routeTickets(page, [
      ticket(12, 7, 'brake_failure', 'CLOSED'),
      ticket(13, 8, 'gps_failure', 'OPEN'),
      ticket(15, 7, 'lock_failure', 'OPEN'),
    ])
    await page.goto('/fleet/vehicles/7')

    await page.getByRole('tab', { name: 'Maintenance' }).click()

    const items = page.getByRole('tabpanel').getByRole('listitem')
    await expect(items).toHaveCount(2)
    await expect(items.first()).toContainText('#12Brake failureHigh · Closed')
    await expect(items.last()).toContainText('#15Lock failureHigh · Open')
    await items.first().getByRole('link', { name: '#12' }).click()
    await expect(page).toHaveURL(/\/maintenance\/12$/)
  })

  test('says when the vehicle has no tickets', async ({ page }, testInfo) => {
    cover(testInfo, 'MT-46')
    await mockVehicleApi(page)
    await routeTickets(page, [ticket(13, 8, 'gps_failure', 'OPEN')])
    await page.goto('/fleet/vehicles/7')

    await page.getByRole('tab', { name: 'Maintenance' }).click()

    await expect(page.getByText('No maintenance tickets for this vehicle.')).toBeVisible()
  })
})
