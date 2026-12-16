// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../test/mockApi'
import { BIKE, pageOf } from '../test/fleet'
import type { FleetVehicle } from '../api/fleetVehicles'
import { dateTime } from '../format'
import { VehicleLifecycle } from './VehicleLifecycle'

const vehicle = (change: Partial<FleetVehicle> = {}) => ({ ...BIKE, status: 'AVAILABLE', ...change }) as FleetVehicle

const HISTORY = [
  { id: 1, fromStatus: null, toStatus: 'AVAILABLE', reason: 'Vehicle registered', occurredAt: '2026-11-22T08:00:00Z' },
  { id: 2, fromStatus: 'AVAILABLE', toStatus: 'RESERVED', reason: 'Reserved', occurredAt: '2026-11-22T09:15:00Z' },
]
const openHistory = () => userEvent.click(screen.getByRole('tab', { name: 'Status history' }))

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehicleLifecycle', () => {
  it('deactivates an active vehicle and reports it', { meta: { requirements: ['MT-32'] } }, async () => {
    const fetch = mockApi(() => [200, vehicle({ active: false })])
    const onChange = vi.fn()
    render(<VehicleLifecycle vehicle={vehicle()} onChange={onChange} />)

    await userEvent.click(screen.getByRole('button', { name: 'Deactivate vehicle' }))

    expect(await screen.findByText('Vehicle deactivated.')).toBeTruthy()
    expect(onChange).toHaveBeenCalledWith(vehicle({ active: false }))
    const [url, init] = fetch.mock.calls[0]
    expect([url, init?.method, init?.body]).toEqual(['/api/vehicles/1/activation', 'PATCH', '{"active":false}'])
  })

  it.each(['AVAILABLE', 'RESERVED', 'MAINTENANCE', 'OUT_OF_SERVICE'] as const)('lets a %s vehicle be deactivated', (status) => {
    render(<VehicleLifecycle vehicle={vehicle({ status })} onChange={vi.fn()} />)
    expect(screen.getByRole('button', { name: 'Deactivate vehicle' })).toHaveProperty('disabled', false)
  })

  it('does not let a vehicle in use be deactivated', { meta: { requirements: ['MT-32'] } }, () => {
    render(<VehicleLifecycle vehicle={vehicle({ status: 'IN_USE' })} onChange={vi.fn()} />)

    expect(screen.getByRole('button', { name: 'Deactivate vehicle' })).toHaveProperty('disabled', true)
    expect(screen.getByText("A vehicle in use can't be deactivated until the trip ends.")).toBeTruthy()
  })

  it('activates a deactivated vehicle', { meta: { requirements: ['MT-32'] } }, async () => {
    mockApi(() => [200, vehicle()])
    const onChange = vi.fn()
    render(<VehicleLifecycle vehicle={vehicle({ active: false })} onChange={onChange} />)

    expect(screen.getByText(/^Deactivated\./)).toBeTruthy()
    await userEvent.click(screen.getByRole('button', { name: 'Activate vehicle' }))

    expect(await screen.findByText('Vehicle activated.')).toBeTruthy()
    expect(onChange).toHaveBeenCalledWith(vehicle())
  })

  it('shows what blocks the activation and keeps the vehicle deactivated', { meta: { requirements: ['MT-32'] } }, async () => {
    mockApi(() => [409, { message: 'Vehicle has an open maintenance ticket' }])
    const onChange = vi.fn()
    render(<VehicleLifecycle vehicle={vehicle({ active: false })} onChange={onChange} />)

    await userEvent.click(screen.getByRole('button', { name: 'Activate vehicle' }))

    expect((await screen.findByRole('alert')).textContent).toBe('Vehicle has an open maintenance ticket')
    expect(onChange).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Activate vehicle' })).toHaveProperty('disabled', false)
  })

  it('lists the status changes oldest first, with their reason', { meta: { requirements: ['MT-32'] } }, async () => {
    const fetch = mockApi(() => [200, pageOf(HISTORY)])
    render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)

    await openHistory()

    expect(screen.getByRole('tab', { name: 'Status history' }).getAttribute('aria-selected')).toBe('true')
    const [registered, reserved] = await screen.findAllByRole('listitem')
    expect(registered.textContent).toBe(`AvailableVehicle registered${dateTime(HISTORY[0].occurredAt)}`)
    expect(within(reserved).getByLabelText('to')).toBeTruthy()
    expect(reserved.textContent).toBe(`AvailableReservedReserved${dateTime(HISTORY[1].occurredAt)}`)
    expect(fetch.mock.calls[0][0]).toBe('/api/vehicles/1/status-history?page=0&size=20')
  })

  it('pages through a long history', async () => {
    const fetch = mockApi((url) => [200, pageOf(HISTORY, { page: url.includes('page=1') ? 1 : 0, totalElements: 22, totalPages: 2 })])
    render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)
    await openHistory()

    await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))

    expect(await screen.findByText('Showing 21–22 of 22')).toBeTruthy()
    expect(fetch.mock.calls[1][0]).toBe('/api/vehicles/1/status-history?page=1&size=20')
  })

  it('says when there is no history yet', async () => {
    mockApi(() => [200, pageOf([])])
    render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)
    await openHistory()
    expect(await screen.findByText('No status changes yet.')).toBeTruthy()
  })

  it('shows the error when the history cannot load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)
    await openHistory()
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('goes back to the activation control', async () => {
    mockApi(() => [200, pageOf(HISTORY)])
    render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)
    await openHistory()

    await userEvent.click(screen.getByRole('tab', { name: 'Activation' }))

    expect(screen.getByRole('button', { name: 'Deactivate vehicle' })).toBeTruthy()
    expect(screen.queryByRole('list')).toBeNull()
  })

  it('opens the telemetry of the vehicle', async () => {
    const fetch = mockApi(() => [200, { aggregated: false, bucketSize: null, events: pageOf([]) }])
    render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)

    await userEvent.click(screen.getByRole('tab', { name: 'Telemetry' }))

    expect(within(screen.getByRole('tabpanel')).getByLabelText('Time range')).toBeTruthy()
    expect(await screen.findByText('No telemetry in this period.')).toBeTruthy()
    expect(fetch.mock.calls[0][0]).toMatch(/^\/api\/vehicles\/1\/telemetry\?/)
  })

  describe('maintenance tab', () => {
    const ticket = (id: number, type: string, severity: string, status: string, createdAt: string) => ({
      id,
      vehicleId: 1,
      vehicleSerial: 'MT-024',
      type,
      severity,
      deadline: createdAt,
      assigneeId: null,
      status,
      source: 'MANUAL',
      createdAt,
      closedAt: null,
    })
    const openMaintenance = (tickets: unknown[]) => {
      const fetch = mockApi(() => [200, pageOf(tickets)])
      render(<VehicleLifecycle vehicle={vehicle()} onChange={vi.fn()} />)
      return userEvent.click(screen.getByRole('tab', { name: 'Maintenance' })).then(() => fetch)
    }

    it('lists the vehicle tickets, each linking to its page', async () => {
      const fetch = await openMaintenance([
        ticket(12, 'brake_failure', 'HIGH', 'CLOSED', '2026-11-22T08:00:00Z'),
        ticket(15, 'gps_failure', 'LOW', 'OPEN', '2026-12-01T10:30:00Z'),
      ])

      const items = await within(screen.getByRole('tabpanel')).findAllByRole('listitem')
      expect(items.map((li) => li.textContent)).toEqual([
        `#12Brake failureHigh · Closed${dateTime('2026-11-22T08:00:00Z')}`,
        `#15GPS failureLow · Open${dateTime('2026-12-01T10:30:00Z')}`,
      ])
      expect(within(items[0]).getByRole('link', { name: '#12' }).getAttribute('href')).toBe('/maintenance/12')
      expect(fetch.mock.calls.at(-1)?.[0]).toBe('/api/tickets?page=0&size=20&vehicleId=1')
    })

    it('says when the vehicle has no tickets', async () => {
      await openMaintenance([])

      expect(await screen.findByText('No maintenance tickets for this vehicle.')).toBeTruthy()
    })
  })
})
