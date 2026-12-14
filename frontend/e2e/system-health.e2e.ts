import { expect, test, type Page } from '@playwright/test'
import { API_DEGRADED, HEALTHY } from '../src/test/health'
import { cover } from './xray'

const mockTechnicalApi = (page: Page, body: unknown) => page.route('**/api/dashboard/technical', (route) => route.fulfill({ json: body }))
const indicators = (page: Page) => page.getByRole('region', { name: 'Technical indicators' })

test('shows the indicators of a healthy service', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-51')
  await mockTechnicalApi(page, HEALTHY)
  await page.goto('/admin/system-health')

  await expect(page.getByText('All services are healthy.')).toBeVisible()
  await expect(indicators(page)).toContainText('240')
  await expect(indicators(page)).toContainText('0.42%')
  await expect(page.getByText('No active alerts.')).toBeVisible()
})

test('warns about a degraded service and its active alert', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-51')
  await mockTechnicalApi(page, API_DEGRADED)
  await page.goto('/admin/system-health')

  await expect(page.getByText('Service degraded: API above threshold.')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Active alerts' }).getByRole('listitem')).toHaveText([
    /API7\.5% observed · threshold 5%Since/,
  ])
})

test('reaches system health from the admin nav', async ({ page }) => {
  await mockTechnicalApi(page, HEALTHY)
  await page.route('**/api/users?*', (route) =>
    route.fulfill({ json: { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } }),
  )
  await page.goto('/admin/users')
  await page.getByRole('link', { name: 'System health' }).click()
  await expect(page).toHaveURL(/\/admin\/system-health$/)
  await expect(page.getByRole('heading', { name: 'System health' })).toBeVisible()
})
