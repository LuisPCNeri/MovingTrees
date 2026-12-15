import { expect, test } from '@playwright/test'
import { NOW, mockTicketsApi } from './ticketsApi'
import { cover } from './xray'

// 1×1 PNG, standing in for the photo Paulo attached
const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')
const report = (id: number, vehicleId: number, serial: string, description: string) => ({
  id,
  vehicleId,
  vehicleSerial: serial,
  type: 'other',
  severity: 'MEDIUM',
  deadline: new Date(Date.parse(NOW) + 24 * 3_600_000).toISOString(),
  assigneeId: null,
  status: 'OPEN',
  source: 'FIELD_REPORT',
  createdAt: NOW,
  closedAt: null,
  description,
  reporterName: 'Paulo Reis',
})

// SC-19, operator side: Paulo's field reports reach André's queue; only #1 has a photo stored
test.beforeEach(async ({ page }) => {
  await mockTicketsApi(page, [report(1, 1, 'MT-001', 'Front brake loses pressure'), report(2, 2, 'MT-002', 'Bell is missing')])
  await page.route('**/api/tickets/*/photo', (route) =>
    route.request().url().includes('/tickets/1/')
      ? route.fulfill({ contentType: 'image/png', body: PNG })
      : route.fulfill({ status: 404, json: { message: 'Ticket photo not found' } }),
  )
})

test("André sees Paulo's report with its photo from the queue", async ({ page }, testInfo) => {
  cover(testInfo, 'MT-47')
  await page.goto('/maintenance')
  await expect(page.getByRole('row', { name: /^#1 / })).toContainText('OtherField report')

  await page.getByRole('link', { name: '#1' }).click()
  const report = page.getByRole('region', { name: 'Field report' })
  await expect(report).toContainText('VehicleMT-001 (vehicle #1)')
  await expect(report).toContainText('Reported byPaulo Reis')
  await expect(report).toContainText('Front brake loses pressure')
  const photo = report.getByRole('img', { name: 'Photo reported for MT-001' })
  await expect(photo).toBeVisible()
  expect(await photo.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(1)
})

test('a report without a photo shows a placeholder', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-47')
  await page.goto('/maintenance/2')

  const report = page.getByRole('region', { name: 'Field report' })
  await expect(report).toContainText('Bell is missing')
  await expect(report.getByText('No photo attached.')).toBeVisible()
  await expect(report.getByRole('img')).toHaveCount(0)
})
