import { expect, test, type Page } from '@playwright/test'
import { routeHubs } from './fleet'
import { cover } from './xray'

// at Parque Central (hub 1): a cargo bike for 80 kg / 50 km and a scooter for 25 kg / 40 km
const VEHICLES = [
  { id: 3, uniqueSerial: 'MT-SC-01', type: 'City Scooter Pro', batteryPercent: 90, maxLoadKg: 25, autonomyKm: 40 },
  { id: 1, uniqueSerial: 'MT-CB-01', type: 'Urban Cargo 500', batteryPercent: 82, maxLoadKg: 80, autonomyKm: 50 },
]

// Mimics POST /recommendations: the hub's vehicles that carry the load over the distance, smallest that fits first
async function mockRecommendApi(page: Page) {
  await routeHubs(page)
  await page.route('**/api/recommendations', (route) => {
    const { hubId, loadKg, distanceKm } = route.request().postDataJSON()
    const vehicles = hubId === 1 ? VEHICLES.filter((v) => v.maxLoadKg >= loadKg && v.autonomyKm >= distanceKm) : []
    const unmet = vehicles.length ? [] : ['loadKg']
    const message = vehicles.length ? null : `No available vehicle can carry ${loadKg} kg.`
    return route.fulfill({ json: { hubId, requiredLoadKg: loadKg, requiredDistanceKm: distanceKm, vehicles, unmet, message } })
  })
}

async function search(page: Page, load: string, distance: string) {
  await page.getByLabel(/^Estimated load/).fill(load)
  await page.getByLabel(/^Total distance/).fill(distance)
  await page.getByRole('button', { name: 'Find the best vehicle' }).click()
}

test('validates the task requirements before asking for recommendations', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-36')
  await mockRecommendApi(page)
  const posts: string[] = []
  page.on('request', (r) => r.method() === 'POST' && posts.push(r.url()))
  await page.goto('/recommend')

  await page.getByRole('button', { name: 'Find the best vehicle' }).click()

  await expect(page.getByText('Enter the load in whole kg, more than 0.')).toBeVisible()
  expect(posts).toEqual([])
})

test('ranks the vehicles that fit and opens the reservation of the best one', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-36')
  await mockRecommendApi(page)
  await page.goto('/recommend')

  await search(page, '20', '30')

  await expect(page.getByRole('heading', { name: '2 options for your task' })).toBeVisible()
  const options = page.getByRole('main').getByRole('listitem')
  await expect(options.first()).toContainText('MT-SC-01')
  await expect(options.first()).toContainText('1st choice')
  await expect(options.nth(1)).toContainText('MT-CB-01')

  await page.getByRole('link', { name: 'Reserve recommendation' }).click()
  await expect(page).toHaveURL(/\/vehicles\/3\/reserve$/)
})

test('explains when no vehicle can carry the load', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-36')
  await mockRecommendApi(page)
  await page.goto('/recommend')

  await search(page, '120', '30')

  await expect(page.getByRole('heading', { name: 'No suitable vehicle available' })).toBeVisible()
  await expect(page.getByText('No available vehicle can carry 120 kg.')).toBeVisible()
  await page.getByRole('button', { name: 'Adjust load and distance' }).click()
  await expect(page.getByLabel(/^Estimated load/)).toBeFocused()
})
