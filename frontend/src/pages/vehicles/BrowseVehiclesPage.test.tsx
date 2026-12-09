// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import type { BookableVehicle } from '../../api/vehicles'
import { BrowseVehiclesPage } from './BrowseVehiclesPage'

const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 2 },
  { id: 2, name: 'Jardim Botânico', latitude: 0, longitude: 0, greenSpace: false, occupancy: 0 },
]
const TYPES = [
  { id: 3, name: 'Cargo Bike', batteryCapacity: 750, maxLoad: 60, autonomy: 48, municipalityId: 1 },
  { id: 4, name: 'City Scooter', batteryCapacity: 300, maxLoad: 25, autonomy: 40, municipalityId: 1 },
]
const bike: BookableVehicle = {
  id: 10,
  uniqueSerial: 'MT-CB-01',
  batteryPercent: 63.6,
  hub: { id: 1, name: 'Parque Central' },
  type: { id: 3, name: 'Cargo Bike', batteryCapacity: 750, maxLoad: 60, autonomy: 48 },
}

// GET /hubs and /vehicle-types answer the lists; GET /hubs/{id}/vehicles goes to `vehicles`
function mockVehicles(vehicles: (url: string) => [number, unknown] | Promise<Response> = () => [200, [bike]]) {
  return mockApi((url) => {
    if (url === '/api/hubs') return [200, HUBS]
    if (url === '/api/vehicle-types') return [200, TYPES]
    return vehicles(url)
  })
}
const vehicleUrls = (fetch: ReturnType<typeof mockApi>) =>
  fetch.mock.calls.map(([url]) => url as string).filter((url) => /^\/api\/hubs\/\d+\/vehicles/.test(url))

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('BrowseVehiclesPage', () => {
  it('shows the bookable vehicles of the first hub as cards', async () => {
    const fetch = mockVehicles()
    render(<BrowseVehiclesPage />)

    const card = await screen.findByRole('article', { name: 'Cargo Bike' })
    expect(screen.getByRole('heading', { name: '1 vehicle available' })).toBeTruthy()
    expect(card.textContent).toContain('MT-CB-01')
    expect(card.textContent).toContain('Parque Central')
    expect(card.textContent).toContain('64% battery48 km60 kg')
    expect(within(card).getByRole('meter', { name: 'Battery' }).getAttribute('aria-valuenow')).toBe('63.6')
    expect(within(card).getByRole('link', { name: 'Reserve MT-CB-01' }).getAttribute('href')).toBe('/vehicles/10/reserve')
    expect((screen.getByLabelText('Hub') as HTMLSelectElement).value).toBe('1')
    expect(vehicleUrls(fetch)).toEqual(['/api/hubs/1/vehicles?'])
  })

  it('sends the hub, type, load and range filters', async () => {
    const fetch = mockVehicles()
    render(<BrowseVehiclesPage />)
    await screen.findByRole('article')

    await userEvent.selectOptions(screen.getByLabelText('Hub'), 'Jardim Botânico')
    await userEvent.selectOptions(await screen.findByLabelText('Type'), 'City Scooter')
    await userEvent.type(screen.getByLabelText(/^Minimum load/), '20')
    await userEvent.type(screen.getByLabelText(/^Minimum range/), '35')

    expect(vehicleUrls(fetch).at(-1)).toBe('/api/hubs/2/vehicles?typeId=4&minLoad=20&minAutonomy=35')
  })

  it('does not send a load or range that is not a whole number', async () => {
    const fetch = mockVehicles()
    render(<BrowseVehiclesPage />)
    await screen.findByRole('article')
    const before = vehicleUrls(fetch).length

    await userEvent.type(screen.getByLabelText(/^Minimum load/), '2.5')

    expect(screen.getByText('Enter a whole number, 0 or more.')).toBeTruthy()
    expect(screen.getByLabelText(/^Minimum load/).getAttribute('aria-invalid')).toBe('true')
    expect(vehicleUrls(fetch).slice(before)).toEqual(['/api/hubs/1/vehicles?minLoad=2'])
    expect(screen.queryByRole('article')).toBeNull()
  })

  it('says when no vehicle matches', async () => {
    mockVehicles(() => [200, []])
    render(<BrowseVehiclesPage />)
    expect(await screen.findByText('No vehicles available at this hub match these filters.')).toBeTruthy()
  })

  it('shows a vehicle whose battery is not known yet', async () => {
    mockVehicles(() => [200, [{ ...bike, batteryPercent: null }]])
    render(<BrowseVehiclesPage />)
    const card = await screen.findByRole('article')
    expect(card.textContent).toContain('Battery unknown')
    expect(within(card).queryByRole('meter')).toBeNull()
  })

  it('shows loading while the vehicles are on their way', async () => {
    mockVehicles(() => new Promise<Response>(() => {}))
    render(<BrowseVehiclesPage />)
    expect(await screen.findByText('Loading…')).toBeTruthy()
  })

  it('shows the error when the vehicles fail to load', async () => {
    mockVehicles(() => [500, { message: 'Server error' }])
    render(<BrowseVehiclesPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('says when the municipality has no hubs', async () => {
    const fetch = mockApi((url) => [200, url === '/api/hubs' ? [] : TYPES])
    render(<BrowseVehiclesPage />)
    expect(await screen.findByText('There are no hubs in your municipality yet.')).toBeTruthy()
    expect(vehicleUrls(fetch)).toEqual([])
  })
})
