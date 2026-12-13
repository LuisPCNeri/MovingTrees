import { expect, test, type Page } from '@playwright/test'
import { cover } from './xray'

const CENTRAL = { hubId: 1, hubName: 'Central' }
const JARDIM = { hubId: 2, hubName: 'Jardim Botânico' }
const TARGET = 90

/** yyyy-mm-dd of the 1st of the month `offset` months from now, plus `day - 1` days. */
function dayOf(offset: number, day: number) {
  const d = new Date()
  d.setDate(1)
  d.setMonth(d.getMonth() + offset)
  d.setDate(day)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const lastDayOfLastMonth = () => {
  const d = new Date()
  d.setDate(0)
  return dayOf(-1, d.getDate())
}

// Several weeks of the municipality's data, spread over both hubs.
const VEHICLES = [
  { hubId: 1, count: 6, availability: 95, utilization: 50 },
  { hubId: 2, count: 3, availability: 85, utilization: 30 },
]
const TRIPS = [
  { hubId: 1, day: dayOf(-1, 3) },
  { hubId: 1, day: dayOf(-1, 3) },
  { hubId: 2, day: dayOf(-1, 5) },
  { hubId: 2, day: dayOf(-1, 5) },
  { hubId: 2, day: dayOf(-1, 12) },
  { hubId: 2, day: dayOf(-2, 20) },
  { hubId: 1, day: dayOf(0, 1) },
]
const REPAIRS = [
  { hubId: 1, closedOn: dayOf(-1, 8), hours: 10 },
  { hubId: 2, closedOn: dayOf(-1, 9), hours: 4 },
  { hubId: 2, closedOn: dayOf(-1, 15), hours: 8 },
  { hubId: 2, closedOn: dayOf(-2, 10), hours: 30 },
]

// Mimics the /dashboard endpoints: every figure is worked out from the data above for the asked hub and [from, to).
async function mockDashboardApi(page: Page) {
  const scope = (url: URL) => {
    const q = url.searchParams
    const hubId = Number(q.get('hubId')) || null
    const from = q.get('from') ? new Date(q.get('from')!) : null
    const to = q.get('to') ? new Date(q.get('to')!) : null
    const inHub = (r: { hubId: number }) => !hubId || r.hubId === hubId
    const inPeriod = (day: string) => {
      const t = new Date(`${day}T12:00`)
      return (!from || t >= from) && (!to || t < to)
    }
    return { hubId, inHub, inPeriod }
  }
  await page.route('**/api/dashboard/kpis?*', (route) => {
    const { inHub, inPeriod } = scope(new URL(route.request().url()))
    const fleet = VEHICLES.filter(inHub)
    const total = fleet.reduce((n, v) => n + v.count, 0)
    const share = (key: 'availability' | 'utilization') => Math.round(fleet.reduce((n, v) => n + v[key] * v.count, 0) / total)
    const perDay = new Map<string, number>()
    for (const t of TRIPS.filter((t) => inHub(t) && inPeriod(t.day))) perDay.set(t.day, (perDay.get(t.day) ?? 0) + 1)
    return route.fulfill({
      json: {
        utilizationPercent: share('utilization'),
        availabilityPercent: share('availability'),
        availabilityTargetPercent: TARGET,
        availabilityTargetMet: share('availability') >= TARGET,
        tripsPerDay: [...perDay].sort().map(([day, tripCount]) => ({ day, tripCount })),
      },
    })
  })
  await page.route('**/api/dashboard/repair-time?*', (route) => {
    const { inHub, inPeriod } = scope(new URL(route.request().url()))
    const closed = REPAIRS.filter((r) => inHub(r) && inPeriod(r.closedOn))
    const average = closed.length ? closed.reduce((n, r) => n + r.hours, 0) / closed.length : null
    return route.fulfill({ json: { averageRepairTimeHours: average, closedTicketCount: closed.length } })
  })
  await page.route('**/api/dashboard/hub-distribution*', (route) => {
    const { inHub } = scope(new URL(route.request().url()))
    const hubs = [CENTRAL, JARDIM].filter(inHub)
    return route.fulfill({ json: hubs.map((h) => ({ ...h, vehicleCount: VEHICLES.find((v) => v.hubId === h.hubId)!.count })) })
  })
}

const card = (page: Page, label: string) => page.locator('section[aria-label="Key figures"] > div').filter({ hasText: label })
const bars = (page: Page, title: string) => page.getByRole('region', { name: title }).getByRole('listitem')

test('recalculates the indicators for Jardim Botânico last month and shows the target is not met', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-51')
  await mockDashboardApi(page)
  await page.goto('/admin/dashboard')

  // the whole municipality, all history
  await expect(card(page, 'Availability')).toContainText('92%')
  await expect(card(page, 'Availability')).toContainText('Target met · target 90%')
  await expect(card(page, 'Trips')).toContainText('7')
  await expect(bars(page, 'Vehicles per hub')).toHaveText(['Central6', 'Jardim Botânico3'])

  await page.getByRole('combobox').selectOption({ label: 'Jardim Botânico' })
  await page.getByLabel('From').fill(dayOf(-1, 1))
  await page.getByLabel('To').fill(lastDayOfLastMonth())

  await expect(card(page, 'Trips')).toContainText('3')
  await expect(card(page, 'Availability')).toContainText('85%')
  await expect(card(page, 'Availability')).toContainText('Target not met · target 90%')
  await expect(card(page, 'Utilization')).toContainText('30%')
  await expect(card(page, 'Average repair time')).toContainText('6 h')
  await expect(card(page, 'Average repair time')).toContainText('2 tickets closed')
  await expect(bars(page, 'Trips per day')).toHaveCount(2)
  await expect(bars(page, 'Vehicles per hub')).toHaveText(['Jardim Botânico3'])
})

test('reaches the dashboard from the Analytics section', async ({ page }) => {
  await mockDashboardApi(page)
  await page.goto('/admin/users')
  await page.route('**/api/users?*', (route) =>
    route.fulfill({ json: { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } }),
  )
  await page.getByRole('link', { name: 'Analytics' }).click()
  await expect(page).toHaveURL(/\/admin\/dashboard$/)
  await expect(page.getByRole('heading', { name: 'Analytics' })).toBeVisible()
})
