import { expect, test, type Page } from '@playwright/test'
import { routePaged } from './paged'
import { cover } from './xray'

const MINIMUM_BATTERY = 25
const HUB = { id: 1, name: 'Parque Central' }
const TYPE = { id: 1, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50 }

/**
 * A small in-memory backend for SC-17: telemetry and fault events change a vehicle's unavailability reasons the
 * way the backend does (battery below the municipality minimum, an active fault), and a fault notifies André.
 */
function fleetBackend() {
  const vehicles = ['MT-EB-02', 'MT-CB-01'].map((uniqueSerial, i) => ({
    id: i + 1,
    uniqueSerial,
    status: 'AVAILABLE',
    active: true,
    hub: HUB,
    type: TYPE,
    municipality: { id: 1, name: 'Aveiro' },
    battery: 40,
    fault: false,
  }))
  const notes: { id: number; type: string; reference: string; read: boolean; createdAt: string }[] = []
  const reasons = (v: { battery: number; fault: boolean }) => [
    ...(v.battery < MINIMUM_BATTERY ? ['INSUFFICIENT_BATTERY'] : []),
    ...(v.fault ? ['ACTIVE_FAULT'] : []),
  ]
  const find = (serial: string) => vehicles.find((v) => v.uniqueSerial === serial)!
  return {
    battery: (serial: string, percent: number) => void (find(serial).battery = percent),
    fault: (serial: string) => {
      find(serial).fault = true
      notes.unshift({ id: notes.length + 1, type: 'VEHICLE_FAULT', reference: serial, read: false, createdAt: '2026-12-09T09:00:00Z' })
    },
    async attach(page: Page) {
      await page.route('**/api/fleet/summary*', (route) =>
        route.fulfill({ json: { counts: [{ status: 'AVAILABLE', count: vehicles.length }] } }),
      )
      await page.route('**/api/hubs', (route) => route.fulfill({ json: [{ ...HUB, occupancy: vehicles.length }] }))
      await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: [{ ...TYPE, municipalityId: 1 }] }))
      await page.route('**/api/vehicles?*', (route) => {
        const content = vehicles.map(({ battery, fault, ...v }) => ({ ...v, unavailableReasons: reasons({ ...v, battery, fault }) }))
        return route.fulfill({ json: { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 } })
      })
      await routePaged(page, '**/api/notifications?*', notes, (n, q) => q.get('unread') !== 'true' || !n.read)
    },
  }
}

const status = (page: Page, serial: string) =>
  page
    .getByRole('row', { name: new RegExp(serial) })
    .getByRole('cell')
    .last()
const bell = (page: Page) => page.getByRole('banner').getByRole('link', { name: /^Notifications/ })

// SC-17: low battery and a fault make vehicles unavailable for André, and recovery clears it
test('flags low battery and fault vehicles, notifies André, and clears the flag on recovery', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-45')
  const backend = fleetBackend()
  await backend.attach(page)
  await page.goto('/fleet/dashboard')
  await expect(status(page, 'MT-EB-02')).toHaveText('Available')
  await expect(status(page, 'MT-CB-01')).toHaveText('Available')
  await expect(bell(page)).toHaveAccessibleName('Notifications')

  backend.battery('MT-EB-02', 18)
  backend.fault('MT-CB-01')
  await page.reload()

  await expect(status(page, 'MT-EB-02')).toHaveText('AvailableLow battery')
  await expect(status(page, 'MT-CB-01')).toHaveText('AvailableFault')
  await expect(bell(page)).toHaveAccessibleName('Notifications, 1 unread')
  await bell(page).click()
  await expect(page.getByRole('row', { name: /Fault reported on MT-CB-01/ })).toBeVisible()

  backend.battery('MT-EB-02', 60)
  await page.goto('/fleet/dashboard')

  await expect(status(page, 'MT-EB-02')).toHaveText('Available')
  await expect(status(page, 'MT-CB-01')).toHaveText('AvailableFault')
})
