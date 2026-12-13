import { expect, test, type Page } from '@playwright/test'
import { VEHICLES } from './fleet'
import { routePaged } from './paged'
import { cover } from './xray'

const NOW = '2026-12-13T12:00:00Z'
const HOURS = { LOW: 72, MEDIUM: 24, HIGH: 8, CRITICAL: 2 }

// Mimics GET /vehicles, POST /tickets (deadline = now + the default window for the severity) and GET /tickets in memory
async function mockTicketsApi(page: Page) {
  const tickets: Record<string, unknown>[] = []
  await page.clock.setFixedTime(new Date(NOW))
  await routePaged(page, '**/api/vehicles?*', VEHICLES, () => true)
  await routePaged(page, '**/api/tickets?*', tickets, () => true)
  await page.route('**/api/tickets', (route) => {
    const { vehicleId, type, severity } = route.request().postDataJSON() as {
      vehicleId: number
      type: string
      severity: keyof typeof HOURS
    }
    const ticket = {
      id: tickets.length + 1,
      vehicleId,
      vehicleSerial: VEHICLES.find((v) => v.id === vehicleId)!.uniqueSerial,
      type,
      severity,
      deadline: new Date(Date.parse(NOW) + HOURS[severity] * 3_600_000).toISOString(),
      assigneeId: null,
      status: 'OPEN',
      source: 'MANUAL',
      createdAt: NOW,
      closedAt: null,
    }
    tickets.push(ticket)
    return route.fulfill({ status: 201, json: ticket })
  })
}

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
