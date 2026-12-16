import type { Page } from '@playwright/test'
import { routePaged } from './paged'

const STATUSES = ['AVAILABLE', 'RESERVED', 'IN_USE', 'MAINTENANCE', 'OUT_OF_SERVICE']
export const TYPES = [
  { id: 1, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 },
  { id: 2, name: 'City Scooter Pro', batteryCapacity: 300, maxLoad: 25, autonomy: 40, municipalityId: 1 },
]
export const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 40.6405, longitude: -8.6538, greenSpace: true, municipality: 'Aveiro', occupancy: 16 },
  { id: 2, name: 'Jardim Botânico', latitude: 40.6311, longitude: -8.6589, greenSpace: false, municipality: 'Aveiro', occupancy: 9 },
]
// 25 vehicles so a table (20 per page) has a second page; every third one is at Jardim Botânico
export const VEHICLES = Array.from({ length: 25 }, (_, i) => {
  const { municipalityId, ...type } = TYPES[i % 2]
  const { id, name } = HUBS[i % 3 === 0 ? 1 : 0]
  return {
    id: i + 1,
    uniqueSerial: `MT-${String(i + 1).padStart(3, '0')}`,
    status: STATUSES[i % STATUSES.length],
    active: true,
    hub: { id, name },
    type,
    municipality: { id: municipalityId, name: 'Aveiro' },
    unavailableReasons: [],
  }
})

export const routeHubs = (page: Page) => page.route('**/api/hubs', (route) => route.fulfill({ json: HUBS }))

// Mimics GET /vehicles (filters by hubId, typeId and status, then pages) and GET /fleet/summary (counts by status for a hub).
export async function mockFleetApi(page: Page) {
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await routeHubs(page)
  const at = (hubId: string | null) => VEHICLES.filter((v) => !hubId || v.hub?.id === Number(hubId))
  await routePaged(
    page,
    '**/api/vehicles?*',
    VEHICLES,
    (v, q) =>
      (!q.get('hubId') || v.hub?.id === Number(q.get('hubId'))) &&
      (!q.get('typeId') || v.type.id === Number(q.get('typeId'))) &&
      (!q.get('status') || v.status === q.get('status')),
  )
  await page.route('**/api/fleet/summary*', (route) => {
    const vehicles = at(new URL(route.request().url()).searchParams.get('hubId'))
    return route.fulfill({
      json: { counts: STATUSES.map((status) => ({ status, count: vehicles.filter((v) => v.status === status).length })) },
    })
  })
}
