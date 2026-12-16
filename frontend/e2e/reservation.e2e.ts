import { expect, test, type Page } from '@playwright/test'
import { vehicle } from './hubsApi'
import { BOOKED_AT, CANCELLED_AT, PICKUP_DEADLINE, card, mockReservationsApi, reservation } from './reservationsApi'
import { cover } from './xray'

const history = (page: Page) => page.getByRole('region', { name: 'History' }).getByRole('listitem')

test('a cancelled reservation shows the cancellation in its history', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'RESERVED')
  await mockReservationsApi(page, [bike], [reservation(42, bike, 'CONFIRMED')])
  await page.goto('/reservations')

  const reserved = card(page, 'MT-CB-01')
  await reserved.getByRole('button', { name: 'Cancel reservation' }).click()
  await reserved.getByRole('button', { name: 'Yes, cancel it' }).click()
  await expect(reserved).toContainText('This reservation was cancelled.')
  await reserved.getByRole('link', { name: 'View details' }).click()

  await expect(page).toHaveURL(/\/reservations\/42$/)
  await expect(page.getByRole('article')).toContainText('This reservation was cancelled.')
  await expect(history(page)).toHaveText([/^Confirmed/, /^Cancelled/])
  await expect(history(page).last().locator('time')).toHaveAttribute('datetime', CANCELLED_AT)
})

test('an expired reservation shows it was released at the pickup deadline', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'AVAILABLE')
  await mockReservationsApi(page, [bike], [reservation(44, bike, 'EXPIRED')])
  await page.goto('/reservations/44')

  await expect(page.getByRole('link', { name: 'My reservations' }).first()).toBeVisible()
  await expect(page.getByRole('article')).toContainText('Reservation released because it was not collected.')
  await expect(history(page)).toHaveText([/^Confirmed/, /^Expired/])
  await expect(history(page).first().locator('time')).toHaveAttribute('datetime', BOOKED_AT)
  await expect(history(page).last().locator('time')).toHaveAttribute('datetime', PICKUP_DEADLINE)
})

test('says when the reservation does not exist', async ({ page }) => {
  await mockReservationsApi(page, [], [])
  await page.goto('/reservations/99')

  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Reservation not found')
  await expect(page.getByRole('alert')).toHaveText('This reservation does not exist or is not yours.')
  await expect(page.getByRole('region', { name: 'History' })).toBeHidden()
})

test.describe('start trip', () => {
  // the reservation runs 09:45–11:45 UTC and must be collected by 10:00
  async function openAt(page: Page, time: string, trip: { status: number; json: unknown }) {
    await page.clock.setFixedTime(new Date(`2026-12-09T${time}:00Z`))
    const bike = vehicle(7, 'MT-CB-01', 'RESERVED')
    await mockReservationsApi(page, [bike], [reservation(42, bike, 'CONFIRMED')])
    await page.route('**/api/trips', (route) => route.fulfill(trip))
    await page.goto('/reservations/42')
  }

  test('starts the trip within the pickup window', async ({ page }, testInfo) => {
    cover(testInfo, 'MT-39')
    await openAt(page, '09:50', { status: 201, json: { id: 9 } })

    await page.getByRole('button', { name: 'Start trip' }).click()

    await expect(page.getByRole('article')).toContainText('The vehicle was collected and the trip is under way.')
    await expect(page.getByRole('button', { name: 'Start trip' })).toBeHidden()
  })

  test('keeps the button off before the start time', async ({ page }, testInfo) => {
    cover(testInfo, 'MT-39')
    await openAt(page, '09:30', { status: 201, json: { id: 9 } })

    await expect(page.getByRole('button', { name: 'Start trip' })).toBeDisabled()
    await expect(page.getByRole('article')).toContainText('You can start the trip from')
  })

  test('shows why the trip could not start', async ({ page }, testInfo) => {
    cover(testInfo, 'MT-39')
    await openAt(page, '09:50', { status: 409, json: { message: 'Vehicle is not reserved for this trip', fieldErrors: {} } })

    await page.getByRole('button', { name: 'Start trip' }).click()

    await expect(page.getByRole('alert')).toHaveText('Trip not started: Vehicle is not reserved for this trip')
  })
})
