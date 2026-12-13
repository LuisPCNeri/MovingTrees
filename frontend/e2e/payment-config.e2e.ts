import { expect, test, type Page } from '@playwright/test'
import { cover } from './xray'

/** Mimics GET/PUT /municipalities/me/payment-config over one config kept in memory, so a reload shows what was saved. */
async function mockPaymentConfig(page: Page) {
  let config = { depositAmount: 0, overtimeRatePerMinute: 0 }
  await page.route('**/api/municipalities/me/payment-config', (route) => {
    if (route.request().method() === 'PUT') config = route.request().postDataJSON()
    return route.fulfill({ json: config })
  })
}

// SC-13: Francisca sets the deposit and overtime that her municipality's teams are charged
test('saves the deposit and overtime rate and keeps them after a reload', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-41')
  await mockPaymentConfig(page)
  await page.goto('/admin/payments/config')

  await page.getByLabel(/^Deposit/).fill('10.00')
  await page.getByLabel(/^Overtime rate/).fill('0.50')
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByRole('status')).toHaveText('Saved. Reservations made from now on use these values.')

  await page.reload()
  await expect(page.getByLabel(/^Deposit/)).toHaveValue('10')
  await expect(page.getByLabel(/^Overtime rate/)).toHaveValue('0.5')
})

test('does not save an amount with more than two decimals', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-41')
  let saved = false
  await page.route('**/api/municipalities/me/payment-config', (route) => {
    saved ||= route.request().method() === 'PUT'
    return route.fulfill({ json: { depositAmount: 0, overtimeRatePerMinute: 0 } })
  })
  await page.goto('/admin/payments/config')

  await page.getByLabel(/^Deposit/).fill('10.005')
  await page.getByRole('button', { name: 'Save' }).click()

  await expect(page.getByText('Enter an amount of 0 or more, with up to two decimals.')).toBeVisible()
  expect(saved).toBe(false)
})

test('sends a user who is not an administrator to the forbidden page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-41')
  await page.route('**/api/municipalities/me/payment-config', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden' } }))
  await page.goto('/admin/payments/config')

  await expect(page).toHaveURL(/\/forbidden$/)
})
