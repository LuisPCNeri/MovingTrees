import { devices, expect, test } from '@playwright/test'
import { cover } from './xray'

// a phone screen on the project's Chromium (defaultBrowserType cannot change inside a file)
const { viewport, userAgent, deviceScaleFactor, isMobile, hasTouch } = devices['Pixel 7']
test.use({ viewport, userAgent, deviceScaleFactor, isMobile, hasTouch })

// 1×1 PNG standing in for the reported photo
const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')

test('opens an assigned ticket from the list and shows fault, vehicle, hub, photo and work done', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-48')
  await page.clock.setFixedTime(new Date('2026-12-13T12:00:00Z'))
  await page.route('**/api/technician/tickets', (route) =>
    route.fulfill({
      json: [
        {
          id: 7,
          type: 'brake_failure',
          severity: 'HIGH',
          deadline: '2026-12-14T08:00:00Z',
          status: 'IN_PROGRESS',
          vehicleId: 3,
          vehicleSerial: 'MT-003',
          hubId: 1,
          hubName: 'Parque Central',
        },
      ],
    }),
  )
  await page.route('**/api/tickets/7/interventions', (route) =>
    route.fulfill({
      json: [
        {
          id: 1,
          ticketId: 7,
          vehicleId: 3,
          type: 'INSPECTION',
          notes: 'Front pads worn',
          performedById: 5,
          performedByName: 'Pedro Santos',
          performedAt: '2026-12-13T10:00:00Z',
        },
      ],
    }),
  )
  await page.route('**/api/tickets/7/photo', (route) => route.fulfill({ contentType: 'image/png', body: PNG }))

  await page.goto('/tech/tickets')
  await page.getByRole('link', { name: 'Brake failure on MT-003' }).click()

  await expect(page).toHaveURL(/\/tech\/tickets\/7$/)
  const fault = page.getByRole('article', { name: 'Brake failure' })
  await expect(fault).toContainText('High · In progress')
  await expect(fault).toContainText('VehicleMT-003')
  await expect(fault).toContainText('HubParque Central')
  expect(await page.getByRole('img', { name: 'Photo reported for MT-003' }).evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(1)
  await expect(page.getByRole('region', { name: 'Interventions' })).toContainText('Inspection: Front pads worn')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)

  await page.getByRole('link', { name: '← My repairs' }).click()
  await expect(page).toHaveURL(/\/tech\/tickets$/)
})
