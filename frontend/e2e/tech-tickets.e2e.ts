import { devices, expect, test } from '@playwright/test'
import { cover } from './xray'

// a phone screen on the project's Chromium (defaultBrowserType cannot change inside a file)
const { viewport, userAgent, deviceScaleFactor, isMobile, hasTouch } = devices['Pixel 7']
test.use({ viewport, userAgent, deviceScaleFactor, isMobile, hasTouch })

const ticket = (id: number, type: string, severity: string, deadline: string) => ({
  id,
  type,
  severity,
  deadline,
  status: 'OPEN',
  vehicleId: id,
  vehicleSerial: `MT-00${id}`,
  hubId: 1,
  hubName: 'Parque Central',
})

test.beforeEach(async ({ page }) => {
  await page.clock.setFixedTime(new Date('2026-12-13T12:00:00Z'))
})

test('shows the assigned tickets as cards on a phone, most urgent first', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-48')
  await page.route('**/api/technician/tickets', (route) =>
    route.fulfill({
      json: [ticket(4, 'brake_failure', 'CRITICAL', '2026-12-13T13:00:00Z'), ticket(2, 'gps_failure', 'MEDIUM', '2026-12-14T15:00:00Z')],
    }),
  )
  await page.goto('/tech/tickets')

  const cards = page.getByRole('list', { name: 'Assigned tickets' }).getByRole('listitem')
  await expect(cards).toHaveCount(2)
  await expect(cards.first()).toContainText('Critical · Open · #4')
  await expect(cards.first()).toContainText('Brake failure on MT-004')
  await expect(cards.first()).toContainText('Due soon')
  await expect(cards.last()).toContainText('GPS failure on MT-002')
  // the cards fit the phone screen: no sideways scrolling
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  await expect(page.getByRole('navigation', { name: 'Sections' })).toBeHidden()
})

test('says there are no assigned repairs', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-48')
  await page.route('**/api/technician/tickets', (route) => route.fulfill({ json: [] }))
  await page.goto('/tech/tickets')

  await expect(page.getByText('No assigned repairs. New tickets assigned to you will show up here.')).toBeVisible()
})
