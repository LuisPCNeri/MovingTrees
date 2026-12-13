// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { apiCalls, mockApi } from '../../test/mockApi'
import { WorkerVehiclePage } from './WorkerVehiclePage'

const BIKE = {
  id: 10,
  uniqueSerial: 'MT-CB-01',
  batteryPercent: 82.4,
  hub: { id: 1, name: 'Parque Central' },
  type: { id: 3, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
}

function open(id: string, hubId: string | null = '1') {
  const fetch = mockApi(() => [200, [BIKE]])
  render(<WorkerVehiclePage id={id} hubId={hubId} />)
  return fetch
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('WorkerVehiclePage', () => {
  it("shows the vehicle's battery and specification from its hub's list", async () => {
    const fetch = open('10')

    const card = await screen.findByRole('article', { name: 'Urban Cargo 500' })
    expect(screen.getByRole('meter', { name: 'Battery' }).getAttribute('aria-valuenow')).toBe('82.4')
    const details = [...card.querySelectorAll('dl > div')].map((d) => d.textContent)
    expect(details).toEqual([
      'TypeUrban Cargo 500',
      'HubParque Central',
      'Battery82%',
      'Battery capacity500 Wh',
      'Maximum load80 kg',
      'Range50 km',
    ])
    expect(apiCalls(fetch).map(([url]) => url)).toEqual(['/api/hubs/1/vehicles?'])
  })

  it('offers to reserve a bookable vehicle', async () => {
    open('10')

    expect((await screen.findByRole('link', { name: 'Reserve MT-CB-01' })).getAttribute('href')).toBe('/vehicles/10/reserve')
  })

  it('hides the reserve button for a vehicle that cannot be booked', async () => {
    open('11')

    expect(
      await screen.findByText("This vehicle can't be booked right now. It may be in maintenance, low on battery or at another hub."),
    ).toBeTruthy()
    expect(screen.queryByRole('link', { name: /^Reserve/ })).toBeNull()
  })

  it('points back to the list when the link has no hub', () => {
    const fetch = open('10', null)

    expect(screen.getByRole('link', { name: 'vehicle list' }).getAttribute('href')).toBe('/vehicles')
    expect(screen.queryByRole('link', { name: /^Reserve/ })).toBeNull()
    expect(apiCalls(fetch)).toEqual([])
  })
})
