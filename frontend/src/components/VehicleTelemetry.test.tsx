// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../test/mockApi'
import { pageOf } from '../test/fleet'
import type { TelemetryItem } from '../api/telemetry'
import { VehicleTelemetry } from './VehicleTelemetry'

const NOW = new Date('2026-12-09T12:00:00Z')
const event = (id: number, type: TelemetryItem['type'], payload: Record<string, unknown>, eventTime: string): TelemetryItem => ({
  id,
  type,
  eventTime,
  payload,
  bucketStart: null,
  eventCount: null,
  averageBatteryLevel: null,
  minimumBatteryLevel: null,
  maximumBatteryLevel: null,
})
const bucket = (
  type: TelemetryItem['type'],
  bucketStart: string,
  eventCount: number,
  battery?: [number, number, number],
): TelemetryItem => ({
  ...event(0, type, {}, ''),
  id: null,
  eventTime: null,
  bucketStart,
  eventCount,
  averageBatteryLevel: battery?.[0] ?? null,
  minimumBatteryLevel: battery?.[1] ?? null,
  maximumBatteryLevel: battery?.[2] ?? null,
})
const local = (iso: string) => {
  const d = new Date(iso)
  return `${new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }).format(d)} · ${new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', second: '2-digit' }).format(d)}`
}

// GET /vehicles/7/telemetry answers `items` inside the backend's { aggregated, bucketSize, events } envelope
const mockTelemetry = (items: TelemetryItem[], extra = {}) =>
  mockApi(() => [200, { aggregated: false, bucketSize: null, events: pageOf(items, extra) }])
const query = (fetch: ReturnType<typeof mockApi>, call = -1) =>
  Object.fromEntries(new URL(fetch.mock.calls.at(call)![0] as string, 'http://x').searchParams)
const rows = async () =>
  within(await screen.findByRole('table'))
    .getAllByRole('row')
    .slice(1)
    .map((r) =>
      within(r)
        .getAllByRole('cell')
        .map((c) => c.textContent),
    )

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(NOW)
})
afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('VehicleTelemetry', () => {
  it('asks for the last 24 hours by default', async () => {
    const fetch = mockTelemetry([])
    render(<VehicleTelemetry vehicleId={7} />)
    await screen.findByText('No telemetry in this period.')

    expect((screen.getByLabelText('Time range') as HTMLSelectElement).value).toBe('24')
    expect(fetch.mock.calls[0][0]).toMatch(/^\/api\/vehicles\/7\/telemetry\?/)
    expect(query(fetch)).toEqual({ from: '2026-12-08T12:00:00.000Z', to: '2026-12-09T12:00:00.000Z', page: '0', size: '20' })
  })

  it.each([
    ['Last hour', '2026-12-09T11:00:00.000Z'],
    ['Last 7 days', '2026-12-02T12:00:00.000Z'],
    ['Last 30 days', '2026-11-09T12:00:00.000Z'],
  ])('asks for the chosen range: %s', async (label, from) => {
    const fetch = mockTelemetry([])
    render(<VehicleTelemetry vehicleId={7} />)
    await screen.findByText('No telemetry in this period.')

    await userEvent.selectOptions(screen.getByLabelText('Time range'), label)

    expect(query(fetch)).toMatchObject({ from, to: '2026-12-09T12:00:00.000Z', page: '0' })
  })

  it('shows each event with what it reported', async () => {
    const times = ['2026-12-09T11:50:05Z', '2026-12-09T11:40:00Z', '2026-12-09T11:30:00Z', '2026-12-09T11:20:00Z', '2026-12-09T11:10:00Z']
    mockTelemetry([
      event(5, 'BATTERY', { battery_level: 63.6 }, times[0]),
      event(4, 'LOCK', { locked: false }, times[1]),
      event(3, 'GPS', { latitude: 40.6405, longitude: -8.6538, hub_id: null, moving: true }, times[2]),
      event(2, 'FAULT', { fault_type: 'motor_overheat', severity: 'HIGH' }, times[3]),
      event(1, 'HEARTBEAT', {}, times[4]),
    ])
    render(<VehicleTelemetry vehicleId={7} />)

    expect(await rows()).toEqual([
      [local(times[0]), 'Battery', '64%'],
      [local(times[1]), 'Lock', 'Unlocked'],
      [local(times[2]), 'Position', '40.64050, -8.65380 · moving'],
      [local(times[3]), 'Fault', 'motor overheat · high'],
      [local(times[4]), 'Heartbeat', '—'],
    ])
  })

  it('shows grouped events with their count and battery range', async () => {
    mockTelemetry([bucket('BATTERY', '2026-12-09T11:00:00Z', 12, [64.2, 60, 70]), bucket('LOCK', '2026-12-09T11:00:00Z', 1)])
    render(<VehicleTelemetry vehicleId={7} />)

    expect(await rows()).toEqual([
      [`From ${local('2026-12-09T11:00:00Z')}`, 'Battery', '12 events · average 64% (60%–70%)'],
      [`From ${local('2026-12-09T11:00:00Z')}`, 'Lock', '1 event'],
    ])
  })

  it('pages through the same period', async () => {
    const fetch = mockTelemetry([event(1, 'HEARTBEAT', {}, '2026-12-09T11:10:00Z')], { totalElements: 21, totalPages: 2 })
    render(<VehicleTelemetry vehicleId={7} />)
    await rows()
    vi.setSystemTime(new Date('2026-12-09T12:05:00Z'))

    await userEvent.click(screen.getByRole('button', { name: 'Next page' }))

    expect(query(fetch)).toEqual({ from: '2026-12-08T12:00:00.000Z', to: '2026-12-09T12:00:00.000Z', page: '1', size: '20' })
  })

  it('says when there is no telemetry in the period', async () => {
    mockTelemetry([])
    render(<VehicleTelemetry vehicleId={7} />)
    expect(await screen.findByText('No telemetry in this period.')).toBeTruthy()
    expect(screen.queryByRole('table')).toBeNull()
  })

  it('shows the error when the telemetry fails to load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<VehicleTelemetry vehicleId={7} />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
