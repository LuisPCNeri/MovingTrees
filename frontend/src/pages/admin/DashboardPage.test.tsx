// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { DashboardPage } from './DashboardPage'

const HUBS = [
  { hubId: 1, hubName: 'Central', vehicleCount: 6 },
  { hubId: 2, hubName: 'Jardim Botânico', vehicleCount: 3 },
]
const kpis = (overrides = {}) => ({
  utilizationPercent: 42.5,
  availabilityPercent: 91,
  availabilityTargetPercent: 85,
  availabilityTargetMet: true,
  tripsPerDay: [
    { day: '2026-11-02', tripCount: 4 },
    { day: '2026-11-03', tripCount: 2 },
  ],
  from: '2026-11-01T00:00:00Z',
  to: '2026-12-01T00:00:00Z',
  ...overrides,
})
const repair = (overrides = {}) => ({ averageRepairTimeHours: 5.25, closedTicketCount: 3, ...overrides })

function mockDashboard(k = kpis(), r = repair(), hubs = HUBS) {
  return mockApi((url) => {
    if (url.startsWith('/api/dashboard/kpis')) return [200, k]
    if (url.startsWith('/api/dashboard/repair-time')) return [200, r]
    const hubId = new URLSearchParams(url.split('?')[1]).get('hubId')
    return [200, hubs.filter((h) => !hubId || String(h.hubId) === hubId)]
  })
}
const card = (label: string) => screen.getByText(label).parentElement!

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('DashboardPage', () => {
  it('shows the KPI cards, trips per day and vehicles per hub', async () => {
    mockDashboard()
    render(<DashboardPage />)
    await screen.findByText('42.5%')
    expect(card('Availability').textContent).toContain('91%')
    expect(card('Average repair time').textContent).toContain('5.3 h')
    expect(card('Average repair time').textContent).toContain('3 tickets closed')
    expect(card('Trips').textContent).toContain('6')
    const days = within(screen.getByRole('region', { name: 'Trips per day' })).getAllByRole('listitem')
    expect(days.map((d) => d.textContent)).toEqual(['2 Nov 20264', '3 Nov 20262'])
    const hubs = within(screen.getByRole('region', { name: 'Vehicles per hub' })).getAllByRole('listitem')
    expect(hubs.map((h) => h.textContent)).toEqual(['Central6', 'Jardim Botânico3'])
  })

  it('marks the availability target as met', async () => {
    mockDashboard()
    render(<DashboardPage />)
    expect(await screen.findByText('Target met · target 85%')).toBeTruthy()
  })

  it('marks the availability target as not met', async () => {
    mockDashboard(kpis({ availabilityPercent: 70, availabilityTargetMet: false }))
    render(<DashboardPage />)
    expect(await screen.findByText('Target not met · target 85%')).toBeTruthy()
    expect(card('Availability').textContent).toContain('70%')
  })

  it('shows empty states when there is nothing to measure', async () => {
    mockDashboard(
      kpis({ utilizationPercent: 0, availabilityPercent: null, availabilityTargetMet: null, tripsPerDay: [] }),
      repair({ averageRepairTimeHours: null, closedTicketCount: 0 }),
      [],
    )
    render(<DashboardPage />)
    expect(await screen.findByText('No trips in this period.')).toBeTruthy()
    expect(screen.getByText('No vehicles at hubs yet.')).toBeTruthy()
    expect(card('Availability').textContent).toContain('No data')
    expect(screen.getByText('No fleet to measure · target 85%')).toBeTruthy()
    expect(card('Average repair time').textContent).toContain('No repairs')
    expect(card('Average repair time').textContent).toContain('0 tickets closed')
  })

  it('asks again for the chosen hub and period', async () => {
    const fetch = mockDashboard()
    const user = userEvent.setup()
    render(<DashboardPage />)
    await screen.findByText('42.5%')
    await user.selectOptions(screen.getByLabelText('Hub'), 'Jardim Botânico')

    const from = new Date('2026-11-01T00:00').toISOString()
    const to = new Date('2026-12-01T00:00').toISOString()
    const before = apiCalls(fetch).length
    await user.type(screen.getByLabelText('From'), '2026-11-01')
    // one end of the period is not enough for the backend
    expect(apiCalls(fetch)).toHaveLength(before)
    expect(screen.getByText('Choose both dates to filter by period.')).toBeTruthy()

    await user.type(screen.getByLabelText('To'), '2026-11-30')
    const query = new URLSearchParams({ from, to, hubId: '2' }).toString()
    await vi.waitFor(() => {
      const urls = apiCalls(fetch).map(([url]) => url)
      expect(urls).toContain(`/api/dashboard/kpis?${query}`)
      expect(urls).toContain(`/api/dashboard/repair-time?${query}`)
    })
    // the filter keeps every hub even when the distribution is narrowed to one
    expect(within(screen.getByLabelText('Hub')).getAllByRole('option')).toHaveLength(3)
  })

  it('does not ask while the period ends before it starts', async () => {
    const fetch = mockDashboard()
    const user = userEvent.setup()
    render(<DashboardPage />)
    await screen.findByText('42.5%')
    await user.type(screen.getByLabelText('From'), '2026-11-10')
    await user.type(screen.getByLabelText('To'), '2026-11-01')
    expect(screen.getByText('Choose a date on or after the start.')).toBeTruthy()
    expect(apiCalls(fetch).some(([url]) => url.includes('from='))).toBe(false)
  })

  it('shows the error when the figures cannot load', async () => {
    mockApi((url) => (url.startsWith('/api/dashboard/kpis') ? [500, { message: 'Dashboard unavailable' }] : [200, []]))
    render(<DashboardPage />)
    expect(await screen.findByText('Dashboard unavailable')).toBeTruthy()
  })
})
