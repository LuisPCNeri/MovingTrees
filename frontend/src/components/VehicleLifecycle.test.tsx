// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../test/mockApi'
import { BIKE } from '../test/fleet'
import type { FleetVehicle } from '../api/fleetVehicles'
import { VehicleLifecycle } from './VehicleLifecycle'

const vehicle = (change: Partial<FleetVehicle> = {}) => ({ ...BIKE, status: 'AVAILABLE', ...change }) as FleetVehicle

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehicleLifecycle', () => {
  it('deactivates an active vehicle and reports it', async () => {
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

  it('does not let a vehicle in use be deactivated', () => {
    render(<VehicleLifecycle vehicle={vehicle({ status: 'IN_USE' })} onChange={vi.fn()} />)

    expect(screen.getByRole('button', { name: 'Deactivate vehicle' })).toHaveProperty('disabled', true)
    expect(screen.getByText("A vehicle in use can't be deactivated until the trip ends.")).toBeTruthy()
  })

  it('activates a deactivated vehicle', async () => {
    mockApi(() => [200, vehicle()])
    const onChange = vi.fn()
    render(<VehicleLifecycle vehicle={vehicle({ active: false })} onChange={onChange} />)

    expect(screen.getByText(/^Deactivated\./)).toBeTruthy()
    await userEvent.click(screen.getByRole('button', { name: 'Activate vehicle' }))

    expect(await screen.findByText('Vehicle activated.')).toBeTruthy()
    expect(onChange).toHaveBeenCalledWith(vehicle())
  })

  it('shows what blocks the activation and keeps the vehicle deactivated', async () => {
    mockApi(() => [409, { message: 'Vehicle has an open maintenance ticket' }])
    const onChange = vi.fn()
    render(<VehicleLifecycle vehicle={vehicle({ active: false })} onChange={onChange} />)

    await userEvent.click(screen.getByRole('button', { name: 'Activate vehicle' }))

    expect((await screen.findByRole('alert')).textContent).toBe('Vehicle has an open maintenance ticket')
    expect(onChange).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Activate vehicle' })).toHaveProperty('disabled', false)
  })
})
