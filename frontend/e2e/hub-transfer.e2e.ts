import { expect, test } from '@playwright/test'
import { CENTRAL, JARDIM, mockHubsApi, transfer, vehicle } from './hubsApi'
import { cover } from './xray'

// SC-05 with the API mocked in memory, so a transfer shows up on both hub pages.
test('registers Jardim Botânico, transfers MT-CB-01 there and finds it at the new hub', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-33')
  await mockHubsApi(page, [CENTRAL], [vehicle(7, 'MT-CB-01', 'AVAILABLE')])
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

test('refuses to transfer a vehicle that is in use', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-33')
  await mockHubsApi(page, [CENTRAL, JARDIM], [vehicle(8, 'MT-CB-02', 'IN_USE')])
  await page.goto('/hubs/1')
  const dialog = await transfer(page, 'MT-CB-02', 'Jardim Botânico')

  await expect(dialog.getByRole('alert')).toHaveText("MT-CB-02 is reserved or in use, so it can't be transferred until the trip ends.")
  await dialog.getByRole('button', { name: 'Cancel' }).click()
  await expect(page.getByRole('link', { name: 'MT-CB-02' })).toBeVisible()
})
