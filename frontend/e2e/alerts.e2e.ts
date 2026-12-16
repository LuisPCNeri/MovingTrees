import { expect, test } from '@playwright/test'
import { CENTRAL, JARDIM, mockHubsApi, transfer, vehicle } from './hubsApi'
import { cover } from './xray'

// SC-06 with the API mocked in memory: Jardim Botânico holds one vehicle more than its maximum,
// so it starts with an active alert that a transfer clears.
async function overfullJardim(page: Parameters<typeof mockHubsApi>[0]) {
  await mockHubsApi(
    page,
    [CENTRAL, { ...JARDIM, maxOccupancy: 1 }],
    [vehicle(7, 'MT-CB-01', 'AVAILABLE', JARDIM), vehicle(9, 'MT-CB-03', 'AVAILABLE', JARDIM)],
  )
}

test('an alert disappears after the transfer and shows in the resolved history', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-34')
  await overfullJardim(page)
  await page.goto('/alerts')

  const active = page.getByRole('tabpanel').getByRole('row', { name: /Jardim Botânico/ })
  await expect(active).toContainText('Too many vehicles')
  await page.getByRole('link', { name: 'Jardim Botânico' }).click()

  await expect(page.getByRole('heading', { level: 1, name: 'Jardim Botânico' })).toBeVisible()
  await transfer(page, 'MT-CB-01', 'Parque Central')
  await expect(page.getByRole('status')).toHaveText('MT-CB-01 moved to Parque Central.')

  await page.goto('/alerts')
  await expect(page.getByText('No active alerts. Every hub is within its range.')).toBeVisible()
  await page.getByRole('tab', { name: 'Resolved' }).click()
  const resolved = page.getByRole('tabpanel').getByRole('row', { name: /Jardim Botânico/ })
  await expect(resolved).toContainText('Too many vehicles')
  await expect(page.getByRole('tabpanel').getByRole('columnheader', { name: 'Resolved' })).toBeVisible()
})

test('a refused transfer leaves the alert active', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-34')
  await mockHubsApi(page, [CENTRAL, { ...JARDIM, maxOccupancy: 0 }], [vehicle(8, 'MT-CB-02', 'IN_USE', JARDIM)])
  await page.goto('/hubs/2')
  const dialog = await transfer(page, 'MT-CB-02', 'Parque Central')
  await expect(dialog.getByRole('alert')).toContainText("can't be transferred")

  await page.goto('/alerts')
  await expect(page.getByRole('tabpanel').getByRole('row', { name: /Jardim Botânico/ })).toContainText('Too many vehicles')
})

test('filters the alerts by hub', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-34')
  await overfullJardim(page)
  await page.goto('/alerts')
  await expect(page.getByRole('link', { name: 'Jardim Botânico' })).toBeVisible()

  await page.getByLabel('Hub').selectOption({ label: 'Parque Central' })
  await expect(page.getByText('No active alerts. Every hub is within its range.')).toBeVisible()
})
