import { devices, expect, test } from '@playwright/test'
import { brakeTicket, mockReservationsApi, mockTicketsApi, reserveForAnHour } from './ticketsApi'
import { cover } from './xray'

// a phone screen on the project's Chromium (defaultBrowserType cannot change inside a file)
const { viewport, userAgent, deviceScaleFactor, isMobile, hasTouch } = devices['Pixel 7']

// SC-20: Pedro records an inspection and a brake replacement on his phone, closes the ticket and MT-001 can be reserved again
test('Pedro repairs the brakes, closes the ticket and the vehicle becomes available', async ({ browser }, testInfo) => {
  cover(testInfo, 'MT-48')
  const pedro = await (await browser.newContext({ viewport, userAgent, deviceScaleFactor, isMobile, hasTouch })).newPage()
  const paulo = await (await browser.newContext()).newPage()
  const { tickets } = await mockTicketsApi(pedro, [brakeTicket(5)])
  await pedro.route('**/api/tickets/1/photo', (route) => route.fulfill({ status: 404, json: { message: 'Ticket photo not found' } }))
  await mockReservationsApi(paulo, tickets)

  await reserveForAnHour(paulo)
  await expect(paulo.getByRole('alert')).toHaveText('Reservation rejectedvehicle has an open maintenance ticket')

  await pedro.goto('/tech/tickets')
  await pedro.getByRole('link', { name: 'Brake failure on MT-001' }).click()
  await pedro.getByRole('link', { name: 'Record work or close' }).click()
  await expect(pedro).toHaveURL(/\/tech\/tickets\/1\/intervention$/)

  await pedro.getByRole('radio', { name: 'Inspection' }).check()
  await pedro.getByLabel(/^Notes/).fill('Front brake pads worn down')
  await pedro.getByRole('button', { name: 'Record intervention' }).click()
  await expect(pedro.getByText('Inspection recorded.')).toBeVisible()

  await pedro.getByRole('radio', { name: 'Repair' }).check()
  await pedro.getByRole('button', { name: 'Record intervention' }).click()
  await expect(pedro.getByText('Describe the repair.')).toBeVisible()
  await pedro.getByLabel(/^Notes/).fill('Replaced the front brake pads')
  await pedro.getByRole('button', { name: 'Record intervention' }).click()
  await expect(pedro.getByText('Repair recorded.')).toBeVisible()

  await pedro.getByRole('button', { name: 'Close ticket' }).click()
  await pedro.getByRole('button', { name: 'Yes, close ticket' }).click()
  await expect(pedro.getByText('Ticket #1 closed.', { exact: false })).toBeVisible()
  expect(tickets[0].status).toBe('CLOSED')
  expect(await pedro.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)

  await pedro.getByRole('link', { name: 'Back to my repairs' }).click()
  await expect(pedro.getByText('No assigned repairs.', { exact: false })).toBeVisible()

  await reserveForAnHour(paulo)
  await expect(paulo).toHaveURL(/\/reservations\/42$/)
})
