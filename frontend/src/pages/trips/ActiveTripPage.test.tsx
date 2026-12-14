// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { act, cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { ActiveTripPage } from './ActiveTripPage'

const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 3 },
  { id: 2, name: 'Jardim Botânico', latitude: 0, longitude: 0, greenSpace: false, occupancy: 1 },
]
const TRIP = {
  id: 9,
  status: 'ACTIVE',
  vehicleId: 7,
  vehicleName: 'Urban Cargo 500',
  vehicleCode: 'MT-CB-01',
  hubId: 1,
  hubName: 'Parque Central',
  startAt: '2026-12-09T09:50:00Z',
}
const ENDED = { id: 9, endHubId: 2, startedAt: TRIP.startAt, endedAt: '2026-12-09T10:15:00Z', durationSeconds: 1500, distanceKm: 4 }
const page = (content: unknown[]) => ({ content, page: 0, size: 1, totalElements: content.length, totalPages: 1 })

/** GET /trips answers `trips`, GET /hubs answers HUBS and POST /trips/9/end answers `end`. */
function openTrip(trips: unknown[] = [TRIP], end: [number, unknown] = [200, ENDED]) {
  const fetch = mockApi((url) => {
    if (url === '/api/trips?status=ACTIVE&size=1') return [200, page(trips)]
    if (url === '/api/hubs') return [200, HUBS]
    return end
  })
  render(<ActiveTripPage />)
  return fetch
}
const endAt = async (hub: string) => {
  await screen.findByRole('option', { name: hub })
  await userEvent.selectOptions(screen.getByLabelText('Destination hub'), hub)
  await userEvent.click(screen.getByRole('button', { name: 'End trip' }))
}

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('ActiveTripPage', () => {
  it('shows the vehicle, origin hub and a running timer', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] })
    vi.setSystemTime(new Date('2026-12-09T10:02:05Z'))
    openTrip()

    expect(await screen.findByRole('heading', { name: 'Urban Cargo 500' })).toBeTruthy()
    expect(screen.getByText('MT-CB-01')).toBeTruthy()
    expect(screen.getByText('Parque Central', { selector: 'dd' })).toBeTruthy()
    expect(screen.getByRole('timer', { name: 'Trip duration' }).textContent).toBe('12:05')
    await act(async () => {
      await vi.advanceTimersByTimeAsync(60 * 60 * 1000)
    })
    expect(screen.getByRole('timer', { name: 'Trip duration' }).textContent).toBe('1:12:05')
  })

  it('lists the municipality hubs as destinations', async () => {
    openTrip()

    await screen.findByRole('option', { name: 'Jardim Botânico' })
    expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['Choose a hub', 'Parque Central', 'Jardim Botânico'])
  })

  it('asks for a hub before ending', async () => {
    const fetch = openTrip()
    await screen.findByRole('option', { name: 'Jardim Botânico' })

    await userEvent.click(screen.getByRole('button', { name: 'End trip' }))

    expect(screen.getByText('Choose the hub where you leave the vehicle.')).toBeTruthy()
    expect(fetch.mock.calls.some(([url]) => url === '/api/trips/9/end')).toBe(false)
  })

  it('ends the trip at the chosen hub and shows duration and distance', async () => {
    const fetch = openTrip()

    await endAt('Jardim Botânico')

    expect(await screen.findByRole('heading', { name: 'Trip ended' })).toBeTruthy()
    expect(fetch).toHaveBeenCalledWith('/api/trips/9/end', expect.objectContaining({ method: 'POST', body: JSON.stringify({ hubId: 2 }) }))
    expect(screen.getByRole('status').textContent).toBe('The vehicle was left at Jardim Botânico.')
    expect(screen.getByText('25 min')).toBeTruthy()
    expect(screen.getByText('4 km')).toBeTruthy()
  })

  it('keeps the trip open when the hub is not authorized', async () => {
    openTrip([TRIP], [404, { message: 'Hub not found: 2' }])

    await endAt('Jardim Botânico')

    expect((await screen.findByRole('alert')).textContent).toBe('Trip not ended: Jardim Botânico is not an authorized hub.')
    expect(screen.getByRole('timer', { name: 'Trip duration' })).toBeTruthy()
    expect((screen.getByRole('button', { name: 'End trip' }) as HTMLButtonElement).disabled).toBe(false)
  })

  it('shows the reason for other rejections', async () => {
    openTrip([TRIP], [409, { message: 'Trip is already closed' }])

    await endAt('Parque Central')

    expect((await screen.findByRole('alert')).textContent).toBe('Trip not ended: Trip is already closed')
  })

  it('says so when there is no trip in progress', async () => {
    openTrip([])

    expect((await screen.findByRole('status')).textContent).toBe('You have no trip in progress. Start one from a confirmed reservation.')
  })
})
