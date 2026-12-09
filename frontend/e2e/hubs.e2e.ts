import { expect, test } from '@playwright/test'
import { routeHubs } from './fleet'
import { cover } from './xray'

test('lists the hubs with their vehicle counts and links', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-33')
  await routeHubs(page)
  await page.goto('/hubs')

  const rows = page.getByRole('table').locator('tbody tr')
  await expect(rows).toHaveCount(2)
  await expect(rows.first()).toHaveText('Parque Central40.6405, -8.6538Yes16')
  await expect(rows.last()).toHaveText('Jardim Botânico40.6311, -8.6589No9')
  await expect(page.getByText('2 records')).toBeVisible()
  await expect(page.getByRole('link', { name: 'Jardim Botânico' })).toHaveAttribute('href', '/hubs/2')
})

test('says when the municipality has no hubs', async ({ page }) => {
  await page.route('**/api/hubs', (route) => route.fulfill({ json: [] }))
  await page.goto('/hubs')
  await expect(page.getByText('No hubs yet.')).toBeVisible()
})

test('sends a user who is not a fleet operator away from the hubs page', async ({ page }) => {
  await page.route('**/api/hubs', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden', fieldErrors: {} } }))
  await page.goto('/hubs')
  await expect(page).toHaveURL(/\/forbidden$/)
})
