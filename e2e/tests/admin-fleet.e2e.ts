import { expect, test } from '@playwright/test'
import { HOME, signedInPage, uniqueToken, USERS } from '../support'

test('an operator registers a hub, a vehicle type and a vehicle and sees them persisted', async ({ browser }) => {
  const token = uniqueToken()
  const hubName = `E2E Hub ${token}`
  const typeName = `E2E Type ${token}`
  const serial = `E2E-${token.toUpperCase()}`
  const { page, context } = await signedInPage(browser, USERS.operator, HOME.operator)

  await page.goto('/hubs/new')
  await expect(page.getByRole('heading', { name: 'Register hub' })).toBeVisible()
  await page.getByLabel(/^Name/).fill(hubName)
  await page.getByLabel(/^Latitude/).fill('40.65')
  await page.getByLabel(/^Longitude/).fill('-8.64')
  await page.getByLabel(/green space/).check()
  await page.getByRole('button', { name: 'Save hub' }).click()

  await expect(page).toHaveURL(/\/hubs$/)
  const hubRow = page.getByRole('row', { name: new RegExp(hubName) })
  await expect(hubRow).toContainText('40.6500, -8.6400')
  await expect(hubRow).toContainText('Yes')

  await page.goto('/fleet/vehicle-types')
  await page.getByRole('button', { name: 'New type' }).click()
  const dialog = page.getByRole('dialog', { name: 'New vehicle type' })
  await dialog.getByLabel(/^Name/).fill(typeName)
  await dialog.getByLabel(/^Battery capacity/).fill('500')
  await dialog.getByLabel(/^Maximum load/).fill('80')
  await dialog.getByLabel(/^Range/).fill('60')
  await dialog.getByRole('button', { name: 'Create type' }).click()
  await expect(dialog).toBeHidden()
  await expect(page.getByRole('row', { name: new RegExp(typeName) })).toContainText('500 Wh')

  await page.goto('/fleet/vehicles/new')
  await expect(page.getByRole('heading', { name: 'Register vehicle' })).toBeVisible()
  await page.getByLabel(/^Serial number/).fill(serial)
  await page.getByLabel(/^Type/).selectOption({ label: typeName })
  await page.getByLabel(/^Initial hub/).selectOption({ label: hubName })
  await page.getByRole('button', { name: 'Save vehicle' }).click()

  await expect(page).toHaveURL(/\/fleet\/vehicles$/)
  await page.getByLabel('Hub').selectOption({ label: hubName })
  const vehicleRow = page.getByRole('row', { name: new RegExp(serial) })
  await expect(vehicleRow).toContainText(typeName)
  await expect(vehicleRow).toContainText(hubName)
  await vehicleRow.getByRole('link', { name: serial }).click()

  await expect(page).toHaveURL(/\/fleet\/vehicles\/\d+$/)
  await expect(page.getByRole('heading', { name: serial, exact: true })).toBeVisible()
  const details = page.getByRole('region', { name: 'Vehicle details' })
  await expect(details).toContainText(typeName)
  await expect(details).toContainText(hubName)

  await page.goto('/hubs')
  await page.getByRole('link', { name: hubName }).click()
  await expect(page.getByRole('heading', { name: hubName, exact: true })).toBeVisible()
  const hubDetails = page.getByRole('region', { name: 'Hub details' })
  await expect(hubDetails).toContainText('40.6500, -8.6400')
  await expect(hubDetails).toContainText('Green spaceYes')
  await context.close()
})
