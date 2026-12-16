import { expect, test } from '@playwright/test'
import { HOME, localDateTimeInput, signedInPage, USERS } from '../support'

test('a worker reserves, starts and ends a trip and the resulting occupancy alert and analytics are visible', async ({ browser }) => {
  const worker = await signedInPage(browser, USERS.worker, HOME.worker)
  const page = worker.page

  await page.getByLabel('Hub').selectOption({ label: 'E2E Central Hub' })
  const reserve = page.getByRole('link', { name: 'Reserve E2E-BIKE-01' })
  await expect(reserve).toBeVisible()
  await reserve.click()

  await expect(page.getByRole('heading', { name: 'Reserve a vehicle' })).toBeVisible()
  await page.getByLabel(/^Expected return/).fill(localDateTimeInput(new Date(Date.now() + 30 * 60_000)))
  await page.getByRole('button', { name: 'Confirm reservation' }).click()

  await expect(page).toHaveURL(/\/reservations\/\d+$/)
  await expect(page.getByRole('heading', { name: 'Reservation', exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Start trip' }).click()
  await expect(page.getByRole('article')).toContainText('The vehicle was collected and the trip is under way.')
  await page.getByRole('link', { name: 'Go to the active trip' }).click()

  await expect(page).toHaveURL(/\/trips\/active$/)
  await expect(page.getByRole('heading', { name: 'Active trip' })).toBeVisible()
  await page.getByLabel('Destination hub').selectOption({ label: 'E2E Garden Hub' })
  await page.getByRole('button', { name: 'End trip' }).click()
  await expect(page.getByRole('heading', { name: 'Trip ended' })).toBeVisible()
  await expect(page.getByRole('status')).toHaveText('The vehicle was left at E2E Garden Hub.')
  await worker.context.close()

  const operator = await signedInPage(browser, USERS.operator, HOME.operator)
  await operator.page.goto('/alerts')
  await expect(operator.page.getByRole('heading', { name: 'Occupancy alerts' })).toBeVisible()
  await expect(operator.page.getByRole('row', { name: /E2E Garden Hub/ })).toContainText('Too many vehicles')

  await operator.page.goto('/hubs/overview')
  await expect(operator.page.getByRole('heading', { name: 'Hub occupancy' })).toBeVisible()
  const gardenCard = operator.page
    .getByRole('list', { name: 'Hubs' })
    .getByRole('listitem')
    .filter({ hasText: 'E2E Garden Hub' })
  await expect(gardenCard.getByText('2', { exact: true })).toBeVisible()
  await expect(gardenCard).toContainText('Above range')
  await expect(gardenCard).toContainText('Too many vehicles since')
  await operator.context.close()

  const admin = await signedInPage(browser, USERS.admin, HOME.admin)
  await admin.page.goto('/admin/dashboard')
  await expect(admin.page.getByRole('heading', { name: 'Analytics' })).toBeVisible()
  const figures = admin.page.getByRole('region', { name: 'Key figures' })
  const trips = figures.locator('div').filter({ hasText: /^Trips/ })
  await expect(trips).toContainText(/\d+/)
  const tripsValue = Number((await trips.textContent())?.replace('Trips', '').trim())
  expect(tripsValue).toBeGreaterThan(0)
  const distribution = admin.page.getByRole('region', { name: 'Vehicles per hub' })
  await expect(distribution).toContainText('E2E Garden Hub')
  await admin.context.close()
})
