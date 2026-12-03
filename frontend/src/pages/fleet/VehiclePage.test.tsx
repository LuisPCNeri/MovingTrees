// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { VehiclePage } from './VehiclePage'

const bike = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  status: 'AVAILABLE',
  hub: { id: 1, name: 'parque-central' },
  type: { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
  municipality: { id: 1, name: 'Aveiro' },
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehiclePage', () => {
  it('shows the vehicle with its status and type details', async () => {
    const fetch = mockApi(() => [200, bike])
    render(<VehiclePage id="7" />)

    expect(await screen.findByRole('heading', { level: 1, name: 'MT-CB-01' })).toBeTruthy()
    expect(screen.getByText('Available')).toBeTruthy()
    const details = Object.fromEntries(screen.getAllByRole('term').map((dt) => [dt.textContent, dt.nextElementSibling?.textContent]))
    expect(details).toEqual({
      Type: 'Cargo Bike',
      'Current hub': 'parque-central',
      'Maximum load': '80 kg',
      Range: '50 km',
      'Battery capacity': '500 Wh',
    })
    expect(fetch.mock.calls[0][0]).toBe('/api/vehicles/7')
  })

  it('says when the vehicle does not exist', async () => {
    mockApi(() => [404, { message: 'Vehicle not found: 99' }])
    render(<VehiclePage id="99" />)

    expect((await screen.findByRole('alert')).textContent).toBe('This vehicle does not exist or was removed.')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Vehicle not found')
  })

  it('shows other load errors as they come', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<VehiclePage id="7" />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
