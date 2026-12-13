import { expect, test } from '@playwright/test'
import { mockTicketsApi } from './ticketsApi'
import { cover } from './xray'

test('opens a ticket from the queue and finds it there with its deadline', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-46')
  await mockTicketsApi(page)
  await page.goto('/maintenance')
  await page.getByRole('link', { name: 'New ticket' }).click()

  await page.getByLabel(/^Vehicle/).selectOption({ label: 'MT-001 · Urban Cargo 500' })
  await page.getByLabel(/^Fault type/).selectOption({ label: 'Brake failure' })
  await page.getByLabel(/^Severity/).selectOption({ label: 'High' })
  await expect(page.getByRole('status')).toContainText('High tickets are due within 8 h, by about 13 Dec 2026 · 20:00.')
  await page.getByRole('button', { name: 'Open ticket' }).click()

  await expect(page.getByText('Ticket #1 opened for MT-001. Repair it by 13 Dec 2026 · 20:00.')).toBeVisible()
  await page.getByRole('link', { name: 'Back to the queue' }).click()
  await expect(page.getByRole('row', { name: /^#1 / })).toContainText('MT-001Brake failureHighOpen13 Dec 2026 · 20:00Due soon')
})

test('does not send a ticket with missing fields', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-46')
  let sent = false
  await mockTicketsApi(page)
  page.on('request', (r) => (sent ||= r.method() === 'POST'))
  await page.goto('/maintenance/new')

  await page.getByLabel(/^Severity/).selectOption({ label: 'Low' })
  await page.getByRole('button', { name: 'Open ticket' }).click()

  await expect(page.getByText('Choose the vehicle.')).toBeVisible()
  await expect(page.getByText('Choose the fault type.')).toBeVisible()
  expect(sent).toBe(false)
})
