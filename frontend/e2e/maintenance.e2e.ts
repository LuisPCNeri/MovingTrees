import { expect, test, type Page } from '@playwright/test'
import { routePaged } from './paged'
import { cover } from './xray'

const ticket = (id: number, serial: string, type: string, severity: string, status: string, deadline: string) => ({
  id,
  vehicleId: id + 10,
  vehicleSerial: serial,
  type,
  severity,
  deadline,
  assigneeId: null,
  status,
  source: 'MANUAL',
  createdAt: '2026-12-12T08:00:00Z',
  closedAt: null,
})
// now is 2026-12-13 12:00 UTC: #1 is overdue, #2 is due within a day, #3 has days left, #4 is closed
const TICKETS = [
  ticket(1, 'MT-EB-07', 'motor_overheat', 'CRITICAL', 'OPEN', '2026-12-13T10:00:00Z'),
  ticket(2, 'MT-CB-01', 'brake_failure', 'HIGH', 'IN_PROGRESS', '2026-12-13T18:00:00Z'),
  ticket(3, 'MT-SC-02', 'gps_failure', 'LOW', 'OPEN', '2026-12-16T12:00:00Z'),
  ticket(4, 'MT-EB-01', 'lock_failure', 'MEDIUM', 'CLOSED', '2026-12-10T12:00:00Z'),
]

// Mimics GET /tickets: status, severity and overdue (deadline passed and not closed) filters, then pages
async function mockTicketsApi(page: Page) {
  await page.clock.setFixedTime(new Date('2026-12-13T12:00:00Z'))
  await routePaged(page, '**/api/tickets?*', TICKETS, (t, q) => {
    const overdue = t.status !== 'CLOSED' && Date.parse(t.deadline) < Date.parse('2026-12-13T12:00:00Z')
    return (
      (!q.get('status') || t.status === q.get('status')) &&
      (!q.get('severity') || t.severity === q.get('severity')) &&
      (!q.get('overdue') || String(overdue) === q.get('overdue'))
    )
  })
}
const row = (page: Page, id: number) => page.getByRole('row', { name: new RegExp(`^#${id} `) })

test('shows the ticket queue with deadline indicators and narrows it with the filters', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-46')
  await mockTicketsApi(page)
  await page.goto('/maintenance')

  await expect(page.getByText('4 records')).toBeVisible()
  await expect(row(page, 1)).toContainText('Overdue')
  await expect(row(page, 2)).toContainText('Due soon')
  await expect(row(page, 3)).not.toContainText(/Overdue|Due soon/)
  await expect(row(page, 4)).not.toContainText(/Overdue|Due soon/)

  await page.getByLabel('Deadline').selectOption({ label: 'Overdue only' })
  await expect(page.getByText('1 records')).toBeVisible()
  await expect(row(page, 1)).toContainText('MT-EB-07Motor overheatCriticalOpen')

  await page.getByLabel('Deadline').selectOption({ label: 'Any deadline' })
  await page.getByLabel('Status').selectOption({ label: 'Open' })
  await page.getByLabel('Severity').selectOption({ label: 'Low' })
  await expect(page.getByText('1 records')).toBeVisible()
  await expect(row(page, 3)).toBeVisible()
})

test('says so when no ticket matches', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-46')
  await mockTicketsApi(page)
  await page.goto('/maintenance')

  await page.getByLabel('Status').selectOption({ label: 'Resolved' })

  await expect(page.getByText('No tickets match these filters.')).toBeVisible()
})
