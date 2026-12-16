import { expect, test, type Page } from '@playwright/test'
import { routeHubs, TYPES } from './fleet'
import { vehicle } from './hubsApi'
import { cover } from './xray'

const NOW = new Date('2026-12-09T12:00:00Z')
const at = (iso: string) => new Date(iso).getTime()
type Event = { id: number; type: string; eventTime: string; payload: Record<string, unknown> }

// three battery readings and an unlock in the last hour, and one battery reading two days ago
const EVENTS: Event[] = [
  { id: 1, type: 'BATTERY', eventTime: '2026-12-07T09:10:00Z', payload: { battery_level: 90 } },
  { id: 2, type: 'BATTERY', eventTime: '2026-12-09T11:41:00Z', payload: { battery_level: 58 } },
  { id: 3, type: 'BATTERY', eventTime: '2026-12-09T11:42:00Z', payload: { battery_level: 50 } },
  { id: 4, type: 'BATTERY', eventTime: '2026-12-09T11:43:00Z', payload: { battery_level: 42 } },
  { id: 5, type: 'LOCK', eventTime: '2026-12-09T11:50:00Z', payload: { locked: false } },
]

/** Like the backend: up to an hour returns the events, longer ranges group them per type in 5 min, 1 h or 1 day buckets. */
function history(events: Event[], from: number, to: number) {
  const found = events.filter((e) => at(e.eventTime) >= from && at(e.eventTime) < to).sort((a, b) => at(b.eventTime) - at(a.eventTime))
  const span = to - from
  const hour = 3_600_000
  if (span <= hour) return { aggregated: false, items: found.map((e) => ({ ...e, bucketStart: null })) }
  const size = span <= 24 * hour ? 5 * 60_000 : span <= 7 * 24 * hour ? hour : 24 * hour
  const buckets = new Map<string, Event[]>()
  for (const e of found) {
    const key = `${Math.floor(at(e.eventTime) / size) * size}|${e.type}`
    buckets.set(key, [...(buckets.get(key) ?? []), e])
  }
  const items = [...buckets].map(([key, group]) => {
    const levels = group.map((e) => e.payload.battery_level).filter((l): l is number => typeof l === 'number')
    return {
      id: null,
      type: group[0].type,
      eventTime: null,
      payload: group[0].payload,
      bucketStart: new Date(Number(key.split('|')[0])).toISOString(),
      eventCount: group.length,
      averageBatteryLevel: levels.length ? levels.reduce((a, b) => a + b) / levels.length : null,
      minimumBatteryLevel: levels.length ? Math.min(...levels) : null,
      maximumBatteryLevel: levels.length ? Math.max(...levels) : null,
    }
  })
  return { aggregated: true, items }
}

async function openTelemetry(page: Page, events: Event[]) {
  await page.clock.setFixedTime(NOW)
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await routeHubs(page)
  await page.route('**/api/vehicles/7', (route) => route.fulfill({ json: vehicle(7, 'MT-EB-02', 'AVAILABLE') }))
  await page.route('**/api/vehicles/7/telemetry?*', (route) => {
    const q = new URL(route.request().url()).searchParams
    const { aggregated, items } = history(events, at(q.get('from')!), at(q.get('to')!))
    return route.fulfill({
      json: { aggregated, bucketSize: null, events: { content: items, page: 0, size: 20, totalElements: items.length, totalPages: 1 } },
    })
  })
  await page.goto('/fleet/vehicles/7')
  await page.getByRole('tab', { name: 'Telemetry' }).click()
}
const rows = (page: Page) => page.getByRole('tabpanel').getByRole('row')

test.use({ timezoneId: 'UTC' })

test('shows the battery history grouped over the last 24 hours', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-44')
  await openTelemetry(page, EVENTS)

  await expect(page.getByLabel('Time range')).toHaveValue('24')
  await expect(rows(page)).toHaveText([
    'WhenEventDetails',
    'From 9 Dec 2026 · 11:50:00Lock1 event',
    'From 9 Dec 2026 · 11:40:00Battery3 events · average 50% (42%–58%)',
  ])
})

test('switches to each event of the last hour and to the last 7 days', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-44')
  await openTelemetry(page, EVENTS)
  await expect(rows(page)).toHaveCount(3)

  await page.getByLabel('Time range').selectOption({ label: 'Last hour' })
  await expect(rows(page)).toHaveText([
    'WhenEventDetails',
    '9 Dec 2026 · 11:50:00LockUnlocked',
    '9 Dec 2026 · 11:43:00Battery42%',
    '9 Dec 2026 · 11:42:00Battery50%',
    '9 Dec 2026 · 11:41:00Battery58%',
  ])

  await page.getByLabel('Time range').selectOption({ label: 'Last 7 days' })
  await expect(rows(page).last()).toHaveText('From 7 Dec 2026 · 09:00:00Battery1 event · average 90% (90%–90%)')
})

test('says when the vehicle sent no telemetry in the period', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-44')
  await openTelemetry(page, EVENTS.slice(0, 1))

  await expect(page.getByText('No telemetry in this period.')).toBeVisible()
  await page.getByLabel('Time range').selectOption({ label: 'Last 7 days' })
  await expect(rows(page).last()).toContainText('Battery1 event · average 90%')
})
