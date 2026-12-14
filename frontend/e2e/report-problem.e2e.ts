import { expect, test, type Page } from '@playwright/test'
import { HUBS, TYPES } from './fleet'
import { cover } from './xray'

const [CENTRAL] = HUBS
const BIKE = { id: 7, uniqueSerial: 'MT-CB-01', batteryPercent: 80, hub: { id: CENTRAL.id, name: CENTRAL.name }, type: TYPES[0] }
// a tiny valid PNG, enough for the browser to preview it
const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64')

/** Mimics GET /hubs, the hub's vehicles and POST /tickets/reports, keeping what each report sent. */
async function mockReportApi(page: Page) {
  const reports: string[] = []
  await page.route('**/api/hubs', (route) => route.fulfill({ json: HUBS }))
  await page.route(/\/api\/hubs\/\d+\/vehicles/, (route) => route.fulfill({ json: [BIKE] }))
  await page.route('**/api/tickets/reports', (route) => {
    reports.push(route.request().postDataBuffer()!.toString('latin1'))
    return route.fulfill({ status: 201, json: { id: 31, vehicleSerial: BIKE.uniqueSerial, source: 'FIELD_REPORT' } })
  })
  return reports
}

// SC-19 (field side): Paulo reports a damaged brake on MT-CB-01 at Parque Central with a photo
test('sends a problem report with a photo', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-47')
  const reports = await mockReportApi(page)
  await page.goto('/report-problem')

  await page.getByRole('combobox', { name: 'Vehicle', exact: true }).selectOption({ label: 'MT-CB-01 · Urban Cargo 500' })
  await page.getByLabel(/^Description/).fill('front brake loses pressure')
  await page.getByLabel(/^Photo/).setInputFiles({ name: 'brake.png', mimeType: 'image/png', buffer: PNG })
  await expect(page.getByRole('img', { name: 'Photo preview' })).toBeVisible()
  await page.getByRole('button', { name: 'Send report' }).click()

  await expect(page.getByRole('status')).toHaveText('Report sent. Ticket #31 was opened for MT-CB-01.')
  expect(reports).toHaveLength(1)
  expect(reports[0]).toMatch(/name="vehicleId"\r\n\r\n7\r\n/)
  expect(reports[0]).toMatch(/name="description"\r\n\r\nfront brake loses pressure\r\n/)
  expect(reports[0]).toContain('name="photo"; filename="brake.png"')
})

// SC-19 alternative: a report without a description is not sent and the field is pointed out
test('blocks a report without a description and identifies the field', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-47')
  const reports = await mockReportApi(page)
  await page.goto('/report-problem')

  await page.getByRole('combobox', { name: 'Vehicle', exact: true }).selectOption({ label: 'MT-CB-01 · Urban Cargo 500' })
  await page.getByRole('button', { name: 'Send report' }).click()

  await expect(page.getByText('Describe the problem.')).toBeVisible()
  await expect(page.getByLabel(/^Description/)).toBeFocused()
  await expect(page.getByLabel(/^Description/)).toHaveAttribute('aria-invalid', 'true')
  expect(reports).toHaveLength(0)
})
