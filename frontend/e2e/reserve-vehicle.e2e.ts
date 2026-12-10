import { expect, test, type Page } from '@playwright/test'
import { cover } from './xray'

// tomorrow, in the local time zone the page's date and time pickers use
const TOMORROW = new Date(Date.now() + 86_400_000).toLocaleDateString('sv')
const at = (time: string) => new Date(`${TOMORROW}T${time}`).toISOString()

// GET /vehicles/7/availability answers `booked`; POST /reservations answers `reply` and records the body
async function mockReserveApi(page: Page, booked: { startAt: string; endAt: string }[], reply: { status: number; json: unknown }) {
  const sent: unknown[] = []
  await page.route('**/api/vehicles/7/availability?*', (route) => route.fulfill({ json: { vehicleId: 7, bookedIntervals: booked } }))
  await page.route('**/api/reservations', (route) => {
    sent.push(route.request().postDataJSON())
    return route.fulfill(reply)
  })
  return sent
}

async function schedule(page: Page, start: string, end: string) {
  await page.getByRole('button', { name: 'Scheduled' }).click()
  await page.getByLabel('Collection date').fill(TOMORROW)
  await page.getByLabel('Start time').selectOption(start)
  await page.getByLabel(/^End time/).selectOption(end)
}

test('reserves a free period and opens the new reservation', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-37')
  const sent = await mockReserveApi(page, [], { status: 201, json: { id: 42 } })
  await page.route('**/api/reservations/42', (route) => route.fulfill({ status: 404, json: { message: 'Reservation not found' } }))
  await page.goto('/vehicles/7/reserve')

  await schedule(page, '10:00', '11:00')
  await page.getByRole('button', { name: 'Confirm reservation' }).click()

  await expect(page).toHaveURL(/\/reservations\/42$/)
  expect(sent).toEqual([{ vehicleId: 7, startAt: at('10:00'), endAt: at('11:00') }])
})

test('marks the times already booked that day', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-37')
  await mockReserveApi(page, [{ startAt: at('10:30'), endAt: at('11:30') }], { status: 201, json: { id: 42 } })
  await page.goto('/vehicles/7/reserve')

  await page.getByRole('button', { name: 'Scheduled' }).click()
  await page.getByLabel('Collection date').fill(TOMORROW)

  await expect(page.getByText('Already booked: 10:30–11:30')).toBeVisible()
  await expect(page.getByLabel('Start time').getByRole('option', { name: '10:30 (booked)' })).toBeDisabled()
})

test('shows the low battery rule the server says the reservation breaks', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-37', 'MT-45')
  await mockReserveApi(page, [], {
    status: 422,
    json: { message: 'Reservation violates a municipal rule', fieldErrors: { reason: 'Vehicle battery is below the minimum.' } },
  })
  await page.goto('/vehicles/7/reserve')

  await schedule(page, '10:00', '11:00')
  await page.getByRole('button', { name: 'Confirm reservation' }).click()

  await expect(page.getByRole('alert')).toHaveText('Reservation rejectedVehicle battery is below the minimum.')
  await expect(page).toHaveURL(/\/vehicles\/7\/reserve$/)
})
