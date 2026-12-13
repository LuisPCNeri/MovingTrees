import { expect, test, type Page } from '@playwright/test'
import { routePaged } from './paged'
import { cover } from './xray'

const TEAMS = [
  { id: 3, name: 'Parks and Gardens' },
  { id: 4, name: 'Street Cleaning' },
]
const entry = (id: number, team: (typeof TEAMS)[number], date: string, type: string, amount: number) => ({
  id,
  teamId: team.id,
  teamName: team.name,
  workerId: 8,
  workerName: team.id === 3 ? 'Paulo Silva' : 'Rita Costa',
  vehicleId: 12,
  vehicleSerial: 'MT-EB-12',
  date,
  type,
  amount,
  testTransaction: true,
})
const LEDGER = [
  entry(1, TEAMS[0], '2026-12-09T12:30:00Z', 'OVERTIME_CHARGE', 2.5),
  entry(2, TEAMS[0], '2026-12-09T12:30:00Z', 'DEPOSIT_RELEASE', -10),
  entry(3, TEAMS[0], '2026-12-09T09:45:00Z', 'DEPOSIT_HOLD', 10),
  entry(4, TEAMS[1], '2026-11-20T10:00:00Z', 'DEPOSIT_HOLD', 10),
]

// Mimics GET /teams and GET /payments (teamId, then the [from, to) period, then pages)
async function mockPaymentsApi(page: Page) {
  await page.route('**/api/teams', (route) => route.fulfill({ json: TEAMS }))
  await routePaged(
    page,
    '**/api/payments?*',
    LEDGER,
    (p, q) =>
      (!q.get('teamId') || p.teamId === Number(q.get('teamId'))) &&
      (!q.get('from') || Date.parse(p.date) >= Date.parse(q.get('from')!)) &&
      (!q.get('to') || Date.parse(p.date) < Date.parse(q.get('to')!)),
  )
}
const rows = (page: Page) => page.getByRole('table').getByRole('row')

test('narrows the payment history by team and period', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-42')
  await mockPaymentsApi(page)
  await page.goto('/admin/payments')
  await expect(page.getByText('4 records')).toBeVisible()

  await page.getByLabel('Team').selectOption({ label: 'Parks and Gardens' })
  await expect(page.getByText('3 records')).toBeVisible()
  await expect(rows(page).nth(1)).toContainText('Parks and GardensPaulo SilvaMT-EB-12Overtime€2.50')

  await page.getByLabel('Team').selectOption({ label: 'All teams' })
  await page.getByLabel('From', { exact: true }).fill('2026-11-01')
  await page.getByLabel('To', { exact: true }).fill('2026-11-30')
  await expect(page.getByText('1 records')).toBeVisible()
  await expect(rows(page).nth(1)).toContainText('Street CleaningRita Costa')
})

test('shows an empty state when nothing matches and refuses a backwards period', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-42')
  await mockPaymentsApi(page)
  await page.goto('/admin/payments')

  await page.getByLabel('From', { exact: true }).fill('2027-01-01')
  await expect(page.getByText('No payments for these filters.')).toBeVisible()

  await page.getByLabel('To', { exact: true }).fill('2026-12-01')
  await expect(page.getByText('Choose a date on or after the start.')).toBeVisible()
  await expect(page.getByText('Payment history')).toBeHidden()
})
