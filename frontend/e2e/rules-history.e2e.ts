import { expect, test, type Page } from '@playwright/test'
import { rulesVersion } from '../src/test/rules'
import { cover } from './xray'

const version = (n: number, effectiveAt: string, extra = {}) =>
  rulesVersion(n, effectiveAt, { hubMinimumOccupancy: 2, hubMaximumOccupancy: 5, ...extra })
// newest first, like GET /municipalities/me/rules/history
const HISTORY = [
  version(3, '2026-12-13T12:00:00Z', {
    maxTripDurationMinutes: 120,
    minimumBatteryPercent: 30,
    restrictedVehicleTypes: [{ teamId: 3, vehicleTypeIds: [12] }],
  }),
  version(2, '2026-12-05T10:00:00Z', { minimumBatteryPercent: 30 }),
  version(1, '2026-12-01T09:00:00Z'),
]

async function mockRulesApi(page: Page, history: unknown[]) {
  await page.route('**/api/teams', (route) => route.fulfill({ json: [{ id: 3, name: 'Parks and Gardens' }] }))
  await page.route('**/api/vehicle-types', (route) =>
    route.fulfill({ json: [{ id: 12, name: 'Cargo Tricycle', batteryCapacity: 900, maxLoad: 150, autonomy: 35, municipalityId: 1 }] }),
  )
  await page.route('**/api/municipalities/me/rules/history', (route) => route.fulfill({ json: history }))
  await page.route('**/api/municipalities/me/rules', (route) => route.fulfill({ json: history[0] ?? version(1, '2026-12-01T09:00:00Z') }))
}
const card = (page: Page, n: number) => page.getByRole('listitem', { name: new RegExp(`^Version ${n}`) })

test('opens the history from the rules page and highlights each version’s changes', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-50')
  await mockRulesApi(page, HISTORY)
  await page.goto('/admin/rules')

  await page.getByRole('link', { name: 'See all versions' }).click()

  await expect(page).toHaveURL(/\/admin\/rules\/history$/)
  await expect(page.getByRole('heading', { level: 2 })).toHaveText(['Version 3In force', 'Version 2', 'Version 1'])
  await expect(card(page, 3)).toContainText('2 changes')
  await expect(card(page, 3)).toContainText('120 minwas 240 min')
  await expect(card(page, 3)).toContainText('Cargo Tricycle for Parks and Gardensadded')
  await expect(card(page, 3)).toContainText('30%')
  await expect(card(page, 2)).toContainText('1 change')
  await expect(card(page, 2)).toContainText('30%was 25%')
  await expect(card(page, 1)).toContainText('first version')
  await expect(card(page, 1).getByText(/^was /)).toHaveCount(0)
})

test('says when no version was saved yet', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-50')
  await mockRulesApi(page, [])
  await page.goto('/admin/rules/history')

  await expect(page.getByText('No rules have been saved for your municipality yet.')).toBeVisible()
})
