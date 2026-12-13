import type { Page, Route } from '@playwright/test'
import { TYPES } from './fleet'

const { municipalityId, ...cargo } = TYPES[0]

export interface MockHub {
  id: number
  name: string
  latitude: number
  longitude: number
  greenSpace: boolean
  /** above this many vehicles the hub gets a MAXIMUM alert */
  maxOccupancy?: number
}

export const CENTRAL: MockHub = { id: 1, name: 'Parque Central', latitude: 40.6405, longitude: -8.6538, greenSpace: true }
export const JARDIM: MockHub = { id: 2, name: 'Jardim Botânico', latitude: 40.6311, longitude: -8.6589, greenSpace: false }

export const vehicle = (id: number, uniqueSerial: string, status: string, hub = CENTRAL) => ({
  id,
  uniqueSerial,
  status,
  active: true,
  hub: { id: hub.id, name: hub.name },
  type: cargo,
  municipality: { id: municipalityId, name: 'Aveiro' },
  unavailableReasons: [],
})

/** The number in the request path, counting segments from the end. */
const idIn = (route: Route, fromEnd = -1) => Number(new URL(route.request().url()).pathname.split('/').at(fromEnd))

/**
 * Mimics the hub, transfer and alert endpoints over hubs and vehicles kept in memory, so what one page changes
 * shows on the next. Like the backend, a hub above its maximum gets an active alert, cleared once it is back in range.
 */
export async function mockHubsApi(page: Page, hubs: MockHub[], vehicles: ReturnType<typeof vehicle>[]) {
  const alerts: {
    id: number
    hub: { id: number; name: string }
    limitType: 'MAXIMUM'
    active: boolean
    raisedAt: string
    clearedAt: string | null
  }[] = []
  const count = (h: MockHub) => vehicles.filter((v) => v.hub.id === h.id).length
  const withCounts = (h: MockHub) => ({ ...h, municipality: 'Aveiro', occupancy: count(h) })
  function evaluate() {
    for (const h of hubs) {
      const open = alerts.find((a) => a.hub.id === h.id && a.active)
      const over = h.maxOccupancy !== undefined && count(h) > h.maxOccupancy
      const now = new Date().toISOString()
      if (over && !open)
        alerts.unshift({
          id: alerts.length + 1,
          hub: { id: h.id, name: h.name },
          limitType: 'MAXIMUM',
          active: true,
          raisedAt: now,
          clearedAt: null,
        })
      if (!over && open) Object.assign(open, { active: false, clearedAt: now })
    }
  }
  evaluate()

  await page.route('**/api/hubs', (route) => {
    if (route.request().method() === 'GET') return route.fulfill({ json: hubs.map(withCounts) })
    const hub = { id: hubs.length + 1, ...route.request().postDataJSON() }
    hubs.push(hub)
    return route.fulfill({ status: 201, json: withCounts(hub) })
  })
  await page.route(/\/api\/hubs\/\d+$/, (route) => {
    const hub = hubs.find((h) => h.id === idIn(route))!
    return route.fulfill({ json: { ...withCounts(hub), vehicles: vehicles.filter((v) => v.hub.id === hub.id) } })
  })
  await page.route(/\/api\/vehicles\/\d+\/transfer$/, (route) => {
    const moving = vehicles.find((v) => v.id === idIn(route, -2))!
    if (moving.status === 'IN_USE') return route.fulfill({ status: 409, json: { message: 'Vehicle is in use', fieldErrors: {} } })
    const target = hubs.find((h) => h.id === route.request().postDataJSON().targetHubId)!
    moving.hub = { id: target.id, name: target.name }
    evaluate()
    return route.fulfill({ json: moving })
  })
  await page.route('**/api/alerts?*', (route) => {
    const query = new URL(route.request().url()).searchParams
    const content = alerts.filter(
      (a) => String(a.active) === query.get('active') && (!query.get('hubId') || String(a.hub.id) === query.get('hubId')),
    )
    return route.fulfill({ json: { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 } })
  })
}

/** Opens the transfer dialog of a vehicle on its hub page and sends it to `to`. */
export async function transfer(page: Page, serial: string, to: string) {
  await page.getByRole('button', { name: `Transfer ${serial}` }).click()
  const dialog = page.getByRole('dialog', { name: `Transfer ${serial}` })
  await dialog.getByLabel(/^Destination hub/).selectOption({ label: to })
  await dialog.getByRole('button', { name: 'Transfer' }).click()
  return dialog
}
