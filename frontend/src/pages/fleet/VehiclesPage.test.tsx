// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BIKE as bike, callsTo, mockFleet, pageOf as page } from '../../test/fleet'
import { VehiclesPage } from './VehiclesPage'

const vehicleUrls = (fetch: ReturnType<typeof mockFleet>) => callsTo(fetch, '/api/vehicles')

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehiclesPage', () => {
  it('shows each vehicle with its type, hub, capacity and status', { meta: { requirements: ['MT-35'] } }, async () => {
    const fetch = mockFleet(() => [200, page([bike])])
    render(<VehiclesPage />)

    const table = await screen.findByRole('table')
    expect(
      within(table)
        .getAllByRole('columnheader')
        .map((th) => th.textContent),
    ).toEqual(['Code', 'Type', 'Hub', 'Capacity', 'Status'])
    expect(within(table).getAllByRole('row')[1].textContent).toBe('MT-024Urban Cargo 500Parque Central80 kgReserved')
    expect(vehicleUrls(fetch)).toEqual(['/api/vehicles?page=0&size=20'])
  })

  it('asks for the next page', async () => {
    const fetch = mockFleet((url) => [200, page([bike], { page: url.includes('page=1') ? 1 : 0, totalElements: 21, totalPages: 2 })])
    render(<VehiclesPage />)

    await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))
    expect(await screen.findByText('Showing 21–21 of 21')).toBeTruthy()
    expect(vehicleUrls(fetch)[1]).toBe('/api/vehicles?page=1&size=20')
  })

  it('marks a vehicle that has no hub', async () => {
    mockFleet(() => [200, page([{ ...bike, hub: null }])])
    render(<VehiclesPage />)
    expect(await screen.findByText('No hub')).toBeTruthy()
  })

  it('says when there are no vehicles', async () => {
    mockFleet(() => [200, page([])])
    render(<VehiclesPage />)
    expect(await screen.findByText('No vehicles found.')).toBeTruthy()
  })

  it('shows the error when the list cannot load', async () => {
    mockFleet(() => [500, { message: 'Server error' }])
    render(<VehiclesPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('filters by status and by type, back on the first page', { meta: { requirements: ['MT-35'] } }, async () => {
    const fetch = mockFleet((url) => [200, page([bike], { page: url.includes('page=1') ? 1 : 0, totalElements: 21, totalPages: 2 })])
    render(<VehiclesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))
    await screen.findByText('Showing 21–21 of 21')

    fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'MAINTENANCE' } })
    await screen.findByText('Showing 1–1 of 21')
    await screen.findByRole('option', { name: 'Urban Cargo 500' })
    fireEvent.change(screen.getByLabelText('Type'), { target: { value: '3' } })
    await vi.waitFor(() => expect(vehicleUrls(fetch)).toHaveLength(4))

    expect(vehicleUrls(fetch).slice(2)).toEqual([
      '/api/vehicles?status=MAINTENANCE&page=0&size=20',
      '/api/vehicles?typeId=3&status=MAINTENANCE&page=0&size=20',
    ])
  })

  it('lists every status as a filter option', async () => {
    mockFleet(() => [200, page([])])
    render(<VehiclesPage />)
    const options = within(screen.getByLabelText('Status'))
      .getAllByRole('option')
      .map((o) => o.textContent)
    expect(options).toEqual(['All statuses', 'Available', 'Reserved', 'In use', 'Maintenance', 'Out of service'])
  })

  it('still lists vehicles when the types cannot load', async () => {
    mockFleet(() => [200, page([bike])], { types: [500, {}] })
    render(<VehiclesPage />)
    expect(await screen.findByText('Could not load vehicle types.')).toBeTruthy()
    expect(await screen.findByText('MT-024')).toBeTruthy()
  })

  it('filters by hub', { meta: { requirements: ['MT-35'] } }, async () => {
    const fetch = mockFleet(() => [200, page([bike])])
    render(<VehiclesPage />)
    await screen.findByRole('option', { name: 'Parque Central' })

    fireEvent.change(screen.getByLabelText('Hub'), { target: { value: '2' } })

    await vi.waitFor(() => expect(vehicleUrls(fetch)).toContain('/api/vehicles?hubId=2&page=0&size=20'))
  })

  it('still lists vehicles when the hubs cannot load', async () => {
    mockFleet(() => [200, page([bike])], { hubs: [500, {}] })
    render(<VehiclesPage />)
    expect(await screen.findByText('Could not load hubs.')).toBeTruthy()
    expect(await screen.findByText('MT-024')).toBeTruthy()
  })
})
