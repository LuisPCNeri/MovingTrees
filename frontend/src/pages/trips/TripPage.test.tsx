// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { TripPage } from './TripPage'

const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 3 },
  { id: 2, name: 'Jardim Botânico', latitude: 0, longitude: 0, greenSpace: false, occupancy: 1 },
]
const TRIP = {
  id: 3,
  status: 'PAST',
  reservationId: 42,
  vehicleId: 7,
  vehicleCode: 'MT-CB-01',
  userId: 8,
  originHubId: 1,
  endHubId: 2,
  startedAt: '2026-12-09T09:50:00Z',
  endedAt: '2026-12-09T12:15:00Z',
  durationSeconds: 8700,
  distanceKm: 4,
}

/** GET /trips/3 answers `trip`, its charges `charges`, GET /hubs HUBS. */
function open(charges: [number, unknown], trip: [number, unknown] = [200, TRIP]) {
  mockApi((url) => {
    if (url === '/api/hubs') return [200, HUBS]
    if (url === '/api/trips/3/charges') return charges
    return trip
  })
  render(<TripPage id="3" />)
}
const breakdown = async () => {
  const section = within(await screen.findByRole('region', { name: 'Charges' }))
  await section.findAllByRole('term')
  return section.getAllByRole('term').map((dt) => `${dt.textContent} ${dt.nextElementSibling?.textContent}`)
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('TripPage', () => {
  it('shows the trip with its hubs, duration and distance', async () => {
    open([200, { tripId: 3, deposit: 10, overtime: 7.25, total: 17.25 }])

    expect((await screen.findByRole('heading', { level: 2, name: 'MT-CB-01' })).closest('article')!.textContent).toContain('Completed')
    await screen.findByText('Jardim Botânico')
    expect([...screen.getByRole('article').querySelectorAll('dd')].map((d) => d.textContent)).toEqual([
      '9 Dec 2026 · 09:50',
      '9 Dec 2026 · 12:15',
      'Parque Central',
      'Jardim Botânico',
      '2 h 25 min',
      '4 km',
    ])
  })

  it('shows the deposit, overtime and total separately', async () => {
    open([200, { tripId: 3, deposit: 10, overtime: 7.25, total: 17.25 }])

    expect(await breakdown()).toEqual(['Deposit €10.00', 'Overtime €7.25', 'Total €17.25'])
  })

  it('keeps a zero overtime line when only the deposit was charged', async () => {
    open([200, { tripId: 3, deposit: 10, overtime: 0, total: 10 }])

    expect(await breakdown()).toEqual(['Deposit €10.00', 'Overtime €0.00', 'Total €10.00'])
  })

  it('says so when no charges were recorded', async () => {
    open([200, { tripId: 3, deposit: 0, overtime: 0, total: 0 }])

    expect(await screen.findByText('No charges were recorded for this trip.')).toBeTruthy()
    expect(within(await screen.findByRole('region', { name: 'Charges' })).queryAllByRole('term')).toHaveLength(0)
  })

  it('says so when the trip is not the caller’s or does not exist', async () => {
    open([404, { message: 'Trip not found' }], [404, { message: 'Trip not found: 3' }])

    expect((await screen.findByRole('alert')).textContent).toBe('This trip does not exist or is not yours.')
  })
})
