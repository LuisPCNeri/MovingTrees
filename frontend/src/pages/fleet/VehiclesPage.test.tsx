// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { VehiclesPage } from './VehiclesPage'

const bike = {
  id: 1,
  uniqueSerial: 'MT-024',
  status: 'RESERVED',
  hub: { id: 2, name: 'parque-central' },
  type: { id: 3, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
  municipality: { id: 1, name: 'Aveiro' },
}
const page = (content: unknown[], extra = {}) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1, ...extra })

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehiclesPage', () => {
  it('shows each vehicle with its type, hub, capacity and status', async () => {
    const fetch = mockApi(() => [200, page([bike])])
    render(<VehiclesPage />)

    const table = await screen.findByRole('table')
    expect(within(table).getAllByRole('columnheader').map((th) => th.textContent)).toEqual([
      'Code',
      'Type',
      'Current hub',
      'Capacity',
      'Status',
    ])
    expect(within(table).getAllByRole('row')[1].textContent).toBe('MT-024Urban Cargo 500parque-central80 kgReserved')
    expect(fetch.mock.calls[0][0]).toBe('/api/vehicles?page=0&size=20')
  })

  it('asks for the next page', async () => {
    const fetch = mockApi((url) => [200, page([bike], { page: url.includes('page=1') ? 1 : 0, totalElements: 21, totalPages: 2 })])
    render(<VehiclesPage />)

    await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))
    expect(await screen.findByText('Showing 21–21 of 21')).toBeTruthy()
    expect(fetch.mock.calls[1][0]).toBe('/api/vehicles?page=1&size=20')
  })

  it('says when there are no vehicles', async () => {
    mockApi(() => [200, page([])])
    render(<VehiclesPage />)
    expect(await screen.findByText('No vehicles found.')).toBeTruthy()
  })

  it('shows the error when the list cannot load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<VehiclesPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
