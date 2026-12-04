import { expect, test, type Page, type Route } from '@playwright/test'
import { TYPES } from './fleet'

// SC-05 with the API mocked: the hubs and vehicles live in memory, so a transfer shows up on both hub pages.
const { municipalityId, ...cargo } = TYPES[0]
const CENTRAL = { id: 1, name: 'Parque Central', latitude: 40.6405, longitude: -8.6538, greenSpace: true }
const vehicle = (id: number, uniqueSerial: string, status: string) => ({
  id,
  uniqueSerial,
  status,
  active: true,
  hub: { id: CENTRAL.id, name: CENTRAL.name },
  type: cargo,
  municipality: { id: municipalityId, name: 'Aveiro' },
})

async function mockFleet(page: Page) {
  const hubs = [CENTRAL]
  const vehicles = [vehicle(7, 'MT-CB-01', 'AVAILABLE'), vehicle(8, 'MT-CB-02', 'IN_USE')]
  const withCounts = (h: (typeof hubs)[number]) => ({
    ...h,
    municipality: 'Aveiro',
    occupancy: vehicles.filter((v) => v.hub.id === h.id).length,
  })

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
    return route.fulfill({ json: moving })
  })
}

/** The number in the request path, counting segments from the end. */
const idIn = (route: Route, fromEnd = -1) => Number(new URL(route.request().url()).pathname.split('/').at(fromEnd))

async function transfer(page: Page, serial: string, to: string) {
  await page.getByRole('button', { name: `Transfer ${serial}` }).click()
  const dialog = page.getByRole('dialog', { name: `Transfer ${serial}` })
  await dialog.getByLabel(/^Destination hub/).selectOption({ label: to })
  await dialog.getByRole('button', { name: 'Transfer' }).click()
  return dialog
}

test('registers Jardim Botânico, transfers MT-CB-01 there and finds it at the new hub', async ({ page }) => {
  await mockFleet(page)
  await page.goto('/hubs/new')
  await page.getByLabel(/^Name/).fill('Jardim Botânico')
  await page.getByLabel(/^Latitude/).fill('40.6311')
  await page.getByLabel(/^Longitude/).fill('-8.6589')
  await page.getByRole('button', { name: 'Save hub' }).click()
  await expect(page).toHaveURL(/\/hubs$/)

  await page.getByRole('link', { name: 'Parque Central' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Parque Central' })).toBeVisible()
  const dialog = await transfer(page, 'MT-CB-01', 'Jardim Botânico')

  await expect(dialog).toBeHidden()
  await expect(page.getByRole('status')).toHaveText('MT-CB-01 moved to Jardim Botânico.')
  await expect(page.getByRole('link', { name: 'MT-CB-01' })).toBeHidden()

  await page.goto('/hubs')
  await expect(page.getByRole('row', { name: /Jardim Botânico/ })).toContainText('No1')
  await page.getByRole('link', { name: 'Jardim Botânico' }).click()
  await expect(page.getByRole('table').getByRole('row', { name: /MT-CB-01/ })).toContainText('Available')
})

test('refuses to transfer a vehicle that is in use', async ({ page }) => {
  await mockFleet(page)
  await page.route('**/api/hubs', (route) =>
    route.fulfill({ json: [CENTRAL, { id: 2, name: 'Jardim Botânico', latitude: 40.6311, longitude: -8.6589, greenSpace: false }] }),
  )
  await page.goto('/hubs/1')
  const dialog = await transfer(page, 'MT-CB-02', 'Jardim Botânico')

  await expect(dialog.getByRole('alert')).toHaveText("MT-CB-02 is reserved or in use, so it can't be transferred until the trip ends.")
  await dialog.getByRole('button', { name: 'Cancel' }).click()
  await expect(page.getByRole('link', { name: 'MT-CB-02' })).toBeVisible()
})
