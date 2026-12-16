import { expect, test, type Page } from '@playwright/test'
import { mockFleetApi } from './fleet'
import { cover } from './xray'

const rows = (page: Page) => page.getByRole('table').locator('tbody tr')

test('filters the vehicles by status and type', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-35')
  await mockFleetApi(page)
  await page.goto('/fleet/vehicles')
  await expect(rows(page)).toHaveCount(20)

  await page.getByLabel('Status').selectOption({ label: 'Maintenance' })
  await expect(page.getByText('5 records')).toBeVisible()
  for (const status of await rows(page).locator('td:nth-child(5)').allTextContents()) expect(status).toBe('Maintenance')

  await page.getByLabel('Type').selectOption({ label: 'City Scooter Pro' })
  await expect(page.getByText('3 records')).toBeVisible()
  for (const type of await rows(page).locator('td:nth-child(2)').allTextContents()) expect(type).toBe('City Scooter Pro')
})

test('pages through the vehicles', async ({ page }) => {
  await mockFleetApi(page)
  await page.goto('/fleet/vehicles')
  await expect(page.getByText('Showing 1–20 of 25')).toBeVisible()

  await page.getByRole('button', { name: 'Next page' }).click()
  await expect(page.getByText('Showing 21–25 of 25')).toBeVisible()
  await expect(rows(page).first()).toContainText('MT-021')
  await expect(page.getByRole('button', { name: 'Next page' })).toBeDisabled()
})

test('sends a user who is not a fleet operator away from the vehicles page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden', fieldErrors: {} } }))
  await page.route('**/api/vehicles?*', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden', fieldErrors: {} } }))
  await page.goto('/fleet/vehicles')
  await expect(page).toHaveURL(/\/forbidden$/)
})
