// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { TripsPage } from './TripsPage'

const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 3 },
  { id: 2, name: 'Jardim Botânico', latitude: 0, longitude: 0, greenSpace: false, occupancy: 1 },
]
const trip = (id: number, status: string, endAt: string | null, charges = [10, 0, 10]) => ({
  id,
  status,
  vehicleId: 7,
  vehicleName: 'Urban Cargo 500',
  vehicleCode: 'MT-CB-01',
  hubId: 2,
  hubName: 'Jardim Botânico',
  startAt: '2026-12-09T09:50:00Z',
  endAt,
  depositCharge: charges[0],
  overtimeCharge: charges[1],
  totalCharge: charges[2],
})
const page = (content: unknown[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })
const ACTIVE = trip(9, 'ACTIVE', null)
const PAST = [trip(8, 'PAST', '2026-12-09T11:15:00Z', [10, 2.5, 12.5]), trip(7, 'PAST', '2026-12-10T09:50:00Z')]

/** GET /trips answers the active or past page, GET /trips/{id} the distance, GET /hubs HUBS. */
function open(active: unknown[] = [ACTIVE], past: unknown[] = PAST) {
  const fetch = mockApi((url) => {
    if (url === '/api/hubs') return [200, HUBS]
    if (url.startsWith('/api/trips?status=ACTIVE')) return [200, page(active)]
    if (url.startsWith('/api/trips?status=PAST')) return [200, page(past)]
    const id = Number(url.split('/').at(-1))
    return [200, { id, durationSeconds: 0, distanceKm: id === 8 ? 4.2 : null }]
  })
  render(<TripsPage />)
  return fetch
}
const lastPastQuery = (fetch: ReturnType<typeof mockApi>) =>
  new URL(
    String(
      apiCalls(fetch)
        .filter(([url]) => String(url).includes('status=PAST'))
        .at(-1)?.[0],
    ),
    'http://x',
  ).searchParams

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('TripsPage', () => {
  it('shows the active trip apart from the past ones', async () => {
    open()

    const active = within(screen.getByRole('region', { name: 'In progress' }))
    expect((await active.findByRole('article')).textContent).toContain('Urban Cargo 500 · MT-CB-01')
    expect(active.getByRole('link', { name: 'Go to the active trip' }).getAttribute('href')).toBe('/trips/active')
    expect(within(screen.getByRole('region', { name: 'Past trips' })).queryByText(/Deposit held/)).toBeNull()
  })

  it('lists past trips with duration, distance and charges', async () => {
    open()

    const rows = (await within(screen.getByRole('region', { name: 'Past trips' })).findAllByRole('row')).slice(1)
    await vi.waitFor(() => expect(rows[1].textContent).toContain('Not recorded'))
    expect(rows.map((r) => [...r.querySelectorAll('td')].map((c) => c.textContent))).toEqual([
      ['MT-CB-01 · Urban Cargo 500', 'Jardim Botânico', '9 Dec 2026 · 09:50', '1 h 25 min', '4.2 km', '€10.00', '€2.50', '€12.50'],
      ['MT-CB-01 · Urban Cargo 500', 'Jardim Botânico', '9 Dec 2026 · 09:50', '24 h', 'Not recorded', '€10.00', '€0.00', '€10.00'],
    ])
  })

  it('filters past trips by hub and by a period that includes the whole last day', async () => {
    const fetch = open()
    await screen.findByRole('option', { name: 'Jardim Botânico' })

    await userEvent.selectOptions(screen.getByLabelText('Hub'), 'Jardim Botânico')
    await userEvent.type(screen.getByLabelText('From'), '2026-12-01')
    await userEvent.type(screen.getByLabelText('To'), '2026-12-09')

    await vi.waitFor(() => expect(lastPastQuery(fetch).get('to')).toBe(new Date('2026-12-10T00:00').toISOString()))
    expect(lastPastQuery(fetch).get('hubId')).toBe('2')
    expect(lastPastQuery(fetch).get('from')).toBe(new Date('2026-12-01T00:00').toISOString())
  })

  it('does not search a period that ends before it starts', async () => {
    open()
    await userEvent.type(screen.getByLabelText('From'), '2026-12-09')
    await userEvent.type(screen.getByLabelText('To'), '2026-12-01')

    expect(screen.getByText('Choose a date on or after the start.')).toBeTruthy()
    expect(screen.queryByRole('table')).toBeNull()
  })

  it('says so when there is no active trip and no past trips', async () => {
    open([], [])

    expect(await screen.findByText('No trip in progress.')).toBeTruthy()
    expect(await screen.findByText('No past trips for these filters.')).toBeTruthy()
  })
})
