// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { HubsPage } from './HubsPage'

const central = {
  id: 1,
  name: 'Parque Central',
  latitude: 40.6405,
  longitude: -8.6538,
  greenSpace: true,
  municipality: 'Aveiro',
  occupancy: 19,
}
const garden = {
  id: 2,
  name: 'Jardim Botânico',
  latitude: 40.6311,
  longitude: -8.6589,
  greenSpace: false,
  municipality: 'Aveiro',
  occupancy: 0,
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('HubsPage', () => {
  it('lists each hub with its location, green space and vehicle count', { meta: { requirements: ['MT-33'] } }, async () => {
    const fetch = mockApi(() => [200, [central, garden]])
    render(<HubsPage />)

    const table = await screen.findByRole('table')
    expect(
      within(table)
        .getAllByRole('columnheader')
        .map((th) => th.textContent),
    ).toEqual(['Hub', 'Location', 'Green space', 'Vehicles'])
    const [, first, second] = within(table).getAllByRole('row')
    expect(first.textContent).toBe('Parque Central40.6405, -8.6538Yes19')
    expect(second.textContent).toBe('Jardim Botânico40.6311, -8.6589No0')
    expect(screen.getByText('2 records')).toBeTruthy()
    expect(fetch.mock.calls[0][0]).toBe('/api/hubs')
  })

  it('links each hub to its page and to the registration form', async () => {
    mockApi(() => [200, [central]])
    render(<HubsPage />)
    expect((await screen.findByRole('link', { name: 'Parque Central' })).getAttribute('href')).toBe('/hubs/1')
    expect(screen.getByRole('link', { name: 'New hub' }).getAttribute('href')).toBe('/hubs/new')
  })

  it('says when there are no hubs', async () => {
    mockApi(() => [200, []])
    render(<HubsPage />)
    expect(await screen.findByText('No hubs yet.')).toBeTruthy()
  })

  it('shows the error when the hubs cannot load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<HubsPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
