import { expect, test, type Page } from '@playwright/test'
import { routeHubs } from './fleet'
import { cover } from './xray'

const PARKS = { id: 3, name: 'Parks and Gardens' }
const CARGO = { id: 11, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }
const TRICYCLE = { id: 12, name: 'Cargo Tricycle', batteryCapacity: 900, maxLoad: 150, autonomy: 35, municipalityId: 1 }
const bookable = (id: number, uniqueSerial: string, { id: typeId, name, batteryCapacity, maxLoad, autonomy }: typeof CARGO) => ({
  id,
  uniqueSerial,
  batteryPercent: 80,
  hub: { id: 1, name: 'Parque Central' },
  type: { id: typeId, name, batteryCapacity, maxLoad, autonomy },
})
const VEHICLES = [bookable(1, 'MT-CB-01', CARGO), bookable(2, 'MT-TR-01', TRICYCLE)]

/**
 * One in-memory backend shared by Francisca (administrator) and Paulo (Parks and Gardens field worker).
 * Like the backend: PUT stores a new version; field workers lose the types restricted for their team, and a
 * reservation longer than the maximum duration is refused with the rule in `fieldErrors.reason`.
 */
function backend() {
  let rules = {
    id: 1,
    version: 1,
    effectiveAt: '2026-12-01T09:00:00Z',
    maxTripDurationMinutes: 240,
    minimumBatteryPercent: 25,
    pickupWindowMinutes: 15,
    hubMinimumOccupancy: null,
    hubMaximumOccupancy: null,
    depositAmount: 10,
    overtimeRatePerMinute: 0.5,
    availabilityTargetPercent: 90,
    restrictedVehicleTypes: [] as { teamId: number; vehicleTypeIds: number[] }[],
  }
  const allowed = (typeId: number) => !rules.restrictedVehicleTypes.some((r) => r.teamId === PARKS.id && r.vehicleTypeIds.includes(typeId))

  return {
    async admin(page: Page) {
      await page.route('**/api/teams', (route) => route.fulfill({ json: [PARKS] }))
      await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: [CARGO, TRICYCLE] }))
      await page.route('**/api/municipalities/me/rules', (route) => {
        if (route.request().method() === 'PUT')
          rules = { ...route.request().postDataJSON(), id: rules.id + 1, version: rules.version + 1, effectiveAt: new Date().toISOString() }
        return route.fulfill({ json: rules })
      })
    },
    async worker(page: Page) {
      await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: [CARGO, TRICYCLE].filter((t) => allowed(t.id)) }))
      await routeHubs(page)
      await page.route(/\/api\/hubs\/\d+\/vehicles/, (route) => route.fulfill({ json: VEHICLES.filter((v) => allowed(v.type.id)) }))
      await page.route('**/api/vehicles/1/availability?*', (route) => route.fulfill({ json: { vehicleId: 1, bookedIntervals: [] } }))
      await page.route('**/api/reservations/immediate', (route) => {
        const max = rules.maxTripDurationMinutes
        return route.request().postDataJSON().durationMinutes > max
          ? route.fulfill({
              status: 422,
              json: {
                message: `Maximum duration rule violated: period exceeds ${max} minutes`,
                fieldErrors: { reason: `Maximum duration rule violated: period exceeds ${max} minutes` },
              },
            })
          : route.fulfill({ status: 201, json: { id: 42 } })
      })
    },
  }
}

// SC-22: Francisca limits trips to 2 h and hides tricycles from Parks and Gardens; Paulo then gets both rules
test('the rules Francisca saves apply to Paulo at once', async ({ browser }, testInfo) => {
  cover(testInfo, 'MT-50')
  const server = backend()
  const francisca = await (await browser.newContext()).newPage()
  const paulo = await (await browser.newContext()).newPage()
  await server.admin(francisca)
  await server.worker(paulo)

  await francisca.goto('/admin/rules')
  const maxDuration = francisca.getByLabel(/^Maximum trip duration/)
  await expect(maxDuration).toHaveValue('240')
  await maxDuration.fill('120')
  await francisca.getByRole('checkbox', { name: 'Restrict Cargo Tricycle for Parks and Gardens' }).check()
  await francisca.getByRole('button', { name: 'Save rules' }).click()
  await expect(francisca.getByRole('status')).toHaveText('Rules saved. Version 2 is now in force.')

  await paulo.goto('/vehicles')
  await expect(paulo.getByRole('heading', { name: '1 vehicle available' })).toBeVisible()
  await expect(paulo.getByText('MT-TR-01')).toHaveCount(0)
  await expect(paulo.getByLabel('Type').getByRole('option')).toHaveText(['All types', 'Cargo Bike'])

  await paulo.getByRole('link', { name: 'Reserve MT-CB-01' }).click()
  const collection = await paulo.getByLabel('Collection').inputValue()
  const back = new Date(new Date(collection).getTime() + 3 * 3_600_000).toLocaleString('sv').slice(0, 16).replace(' ', 'T')
  await paulo.getByLabel(/^Expected return/).fill(back)
  await paulo.getByRole('button', { name: 'Confirm reservation' }).click()

  await expect(paulo.getByRole('alert')).toHaveText('Reservation rejectedMaximum duration rule violated: period exceeds 120 minutes')
  await expect(paulo).toHaveURL(/\/vehicles\/1\/reserve$/)
})
