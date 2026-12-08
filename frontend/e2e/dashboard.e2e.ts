import { expect, test, type Page } from '@playwright/test'
import { mockFleetApi } from './fleet'
import { cover } from './xray'

const rows = (page: Page) => page.getByRole('table').locator('tbody tr')
const counter = (page: Page, label: string) => page.getByRole('button', { name: new RegExp(`^${label}`) })

test('counts the fleet and lists the vehicles of a counter', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-32')
  await mockFleetApi(page)
  await page.goto('/fleet/dashboard')

  await expect(counter(page, 'Total fleet')).toHaveText('Total fleet25')
  await expect(counter(page, 'Maintenance')).toHaveText('Maintenance5')
  await expect(rows(page)).toHaveCount(20)

  await counter(page, 'Maintenance').click()
  await expect(page.getByText('5 records')).toBeVisible()
  for (const status of await rows(page).locator('td:nth-child(5)').allTextContents()) expect(status).toBe('Maintenance')
  await expect(page.getByLabel('Status')).toHaveValue('MAINTENANCE')

  await counter(page, 'Total fleet').click()
  await expect(page.getByText('25 records')).toBeVisible()
})

test('counts and lists only the chosen hub', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-32')
  await mockFleetApi(page)
  await page.goto('/fleet/dashboard')
  await expect(counter(page, 'Total fleet')).toHaveText('Total fleet25')

  await page.getByLabel('Hub').selectOption({ label: 'Jardim Botânico' })

  await expect(counter(page, 'Total fleet')).toHaveText('Total fleet9')
  await expect(counter(page, 'In use')).toHaveText('In use1')
  await expect(page.getByText('9 records')).toBeVisible()
  for (const hub of await rows(page).locator('td:nth-child(3)').allTextContents()) expect(hub).toBe('Jardim Botânico')
})

test('links each vehicle to its details', async ({ page }) => {
  await mockFleetApi(page)
  await page.goto('/fleet/dashboard')
  await expect(page.getByRole('link', { name: 'MT-001' })).toHaveAttribute('href', '/fleet/vehicles/1')
})
