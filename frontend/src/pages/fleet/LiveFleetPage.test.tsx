// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import type { LiveVehicle } from '../../api/liveFleet'
import { dateTime } from '../../format'
import { LiveFleetPage } from './LiveFleetPage'

/** Stands in for the browser's EventSource so a test can open, drop and feed the stream. */
class FakeStream extends EventTarget {
  static CONNECTING = 0
  static OPEN = 1
  static CLOSED = 2
  static last: FakeStream
  readyState = FakeStream.CONNECTING
  onopen: (() => void) | null = null
  onerror: (() => void) | null = null
  close = vi.fn(() => (this.readyState = FakeStream.CLOSED))
  readonly url: string
  constructor(url: string) {
    super()
    this.url = url
    FakeStream.last = this
  }
  open() {
    this.readyState = FakeStream.OPEN
    act(() => this.onopen?.())
  }
  drop(state = FakeStream.CONNECTING) {
    this.readyState = state
    act(() => this.onerror?.())
  }
  send(vehicle: LiveVehicle) {
    act(() => {
      this.dispatchEvent(new MessageEvent('vehicle-update', { data: JSON.stringify(vehicle) }))
    })
  }
}

const SEEN = '2026-12-09T10:00:00Z'
const LATER = '2026-12-09T10:05:00Z'
const bike: LiveVehicle = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  status: 'AVAILABLE',
  hub: { id: 1, name: 'Parque Central' },
  batteryPercent: 82,
  latitude: 40.6405,
  longitude: -8.6538,
  locked: true,
  lastSeenAt: SEEN,
}
const scooter: LiveVehicle = {
  ...bike,
  id: 9,
  uniqueSerial: 'MT-SC-02',
  hub: null,
  batteryPercent: null,
  latitude: null,
  longitude: null,
  locked: null,
  lastSeenAt: null,
}

const row = async (serial: string) => (await screen.findByRole('link', { name: serial })).closest('tr')!
const cells = async (serial: string) =>
  within(await row(serial))
    .getAllByRole('cell')
    .map((c) => c.textContent)

beforeEach(() => vi.stubGlobal('EventSource', FakeStream))
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('LiveFleetPage', () => {
  it('lists the vehicles with battery, position and lock state', async () => {
    const fetch = mockApi(() => [200, [scooter, bike]])
    render(<LiveFleetPage />)

    expect(await cells('MT-CB-01')).toEqual([
      'MT-CB-01',
      'Available',
      'Parque Central',
      '82%',
      '40.64050, -8.65380',
      'Locked',
      dateTime(SEEN),
    ])
    expect(await cells('MT-SC-02')).toEqual(['MT-SC-02', 'Available', '—', '—', '—', '—', 'No reports yet'])
    expect(fetch.mock.calls[0][0]).toBe('/api/fleet/live')
    expect(FakeStream.last.url).toBe('/api/fleet/live/stream')
  })

  it('updates a vehicle when the stream reports it, without reloading the list', async () => {
    const fetch = mockApi(() => [200, [bike]])
    render(<LiveFleetPage />)
    await row('MT-CB-01')
    FakeStream.last.open()

    FakeStream.last.send({ ...bike, batteryPercent: 41.6, locked: false, latitude: 40.6311, longitude: -8.6589, lastSeenAt: LATER })

    expect(await cells('MT-CB-01')).toEqual([
      'MT-CB-01',
      'Available',
      'Parque Central',
      '42%',
      '40.63110, -8.65890',
      'Unlocked',
      dateTime(LATER),
    ])
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('adds a vehicle that was not in the list yet', async () => {
    mockApi(() => [200, [bike]])
    render(<LiveFleetPage />)
    await row('MT-CB-01')

    FakeStream.last.send({ ...scooter, batteryPercent: 55, lastSeenAt: LATER })

    expect((await cells('MT-SC-02'))[3]).toBe('55%')
  })

  it('keeps an update that arrived before the list', async () => {
    let answer!: (r: Response) => void
    mockApi(() => new Promise<Response>((resolve) => (answer = resolve)))
    render(<LiveFleetPage />)

    FakeStream.last.send({ ...bike, batteryPercent: 30, lastSeenAt: LATER })
    await act(async () => answer(Response.json([bike])))

    expect((await cells('MT-CB-01'))[3]).toBe('30%')
  })

  it('shows when the stream is live, reconnecting or stopped', async () => {
    mockApi(() => [200, [bike]])
    render(<LiveFleetPage />)
    const status = screen.getByRole('status')
    expect(status.textContent).toBe('Connecting…')

    FakeStream.last.open()
    expect(status.textContent).toBe('Live')

    FakeStream.last.drop()
    expect(status.textContent).toBe('Reconnecting…')

    FakeStream.last.open()
    expect(status.textContent).toBe('Live')

    FakeStream.last.drop(FakeStream.CLOSED)
    expect(status.textContent).toBe('Live updates stopped. Reload the page to try again.')
  })

  it('closes the stream when leaving the page', async () => {
    mockApi(() => [200, [bike]])
    const { unmount } = render(<LiveFleetPage />)
    await row('MT-CB-01')

    unmount()

    expect(FakeStream.last.close).toHaveBeenCalled()
  })

  it('says when there are no vehicles', async () => {
    mockApi(() => [200, []])
    render(<LiveFleetPage />)
    expect(await screen.findByText('No vehicles in this municipality yet.')).toBeTruthy()
  })

  it('shows the error when the list fails to load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<LiveFleetPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
