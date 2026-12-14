// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { HubPage } from './HubPage'

const cargo = { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 }
const central = { id: 1, name: 'Parque Central' }
const garden = { id: 2, name: 'Jardim Botânico' }
const bike = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  status: 'AVAILABLE',
  active: true,
  hub: central,
  type: cargo,
  municipality: { id: 1, name: 'Aveiro' },
  unavailableReasons: [],
}
const hub = { ...central, latitude: 40.6405, longitude: -8.6538, greenSpace: true, municipality: 'Aveiro', occupancy: 1, vehicles: [bike] }
const HUBS = [central, garden].map((h) => ({ ...h, latitude: 0, longitude: 0, greenSpace: false, occupancy: 0 }))

type Reply = [number, unknown]
// GET /hubs/1 answers `detail`, GET /hubs answers HUBS, the transfer POST answers `moved`
const mockHub = (detail: Reply, moved: Reply = [200, { ...bike, hub: garden }]) =>
  mockApi((url, init) => (init?.method ? moved : url === '/api/hubs' ? [200, HUBS] : detail))

const dialog = () => within(screen.getByRole('dialog'))

async function openTransfer() {
  await userEvent.click(await screen.findByRole('button', { name: 'Transfer MT-CB-01' }))
  await dialog().findByRole('option', { name: 'Jardim Botânico' })
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('HubPage', () => {
  it('shows the hub details and the vehicles assigned to it', async () => {
    const fetch = mockHub([200, hub])
    render(<HubPage id="1" />)

    expect(await screen.findByRole('heading', { level: 1, name: 'Parque Central' })).toBeTruthy()
    const details = Object.fromEntries(screen.getAllByRole('term').map((dt) => [dt.textContent, dt.nextElementSibling?.textContent]))
    expect(details).toEqual({ Location: '40.6405, -8.6538', 'Green space': 'Yes', Municipality: 'Aveiro', Vehicles: '1' })
    const [, row] = within(screen.getByRole('table')).getAllByRole('row')
    expect(row.textContent).toBe('MT-CB-01Cargo BikeAvailableTransfer')
    expect(within(row).getByRole('link', { name: 'MT-CB-01' }).getAttribute('href')).toBe('/fleet/vehicles/7')
    expect(fetch.mock.calls[0][0]).toBe('/api/hubs/1')
  })

  it('says when the hub has no vehicles', async () => {
    mockHub([200, { ...hub, occupancy: 0, vehicles: [] }])
    render(<HubPage id="1" />)
    expect(await screen.findByText('No vehicles at this hub.')).toBeTruthy()
  })

  it('says when the hub does not exist', async () => {
    mockHub([404, { message: 'Hub not found: 99' }])
    render(<HubPage id="99" />)
    expect((await screen.findByRole('alert')).textContent).toBe('This hub does not exist.')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Hub not found')
  })

  it('shows other load errors as they come', async () => {
    mockHub([500, { message: 'Server error' }])
    render(<HubPage id="1" />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('offers every other hub as a destination, not the current one', { meta: { requirements: ['MT-33'] } }, async () => {
    mockHub([200, hub])
    render(<HubPage id="1" />)
    await openTransfer()

    expect(dialog().getByRole('heading').textContent).toBe('Transfer MT-CB-01')
    const options = dialog()
      .getAllByRole('option')
      .map((o) => o.textContent)
    expect(options).toEqual(['Select a hub', 'Jardim Botânico'])
  })

  it('asks for a destination before sending anything', async () => {
    const fetch = mockHub([200, hub])
    render(<HubPage id="1" />)
    await openTransfer()
    await userEvent.click(dialog().getByRole('button', { name: 'Transfer' }))

    expect(dialog().getByRole('alert').textContent).toBe('Choose the hub to move the vehicle to.')
    expect(fetch.mock.calls.some(([, i]) => i?.method)).toBe(false)
  })

  it('transfers the vehicle and takes it off this hub', { meta: { requirements: ['MT-33'] } }, async () => {
    const fetch = mockHub([200, hub])
    render(<HubPage id="1" />)
    await openTransfer()
    await userEvent.selectOptions(dialog().getByLabelText(/^Destination hub/), 'Jardim Botânico')
    await userEvent.click(dialog().getByRole('button', { name: 'Transfer' }))

    expect((await screen.findByRole('status')).textContent).toBe('MT-CB-01 moved to Jardim Botânico.')
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(screen.getByText('No vehicles at this hub.')).toBeTruthy()
    const [url, init] = fetch.mock.calls.find(([, i]) => i?.method)!
    expect([url, init!.method]).toEqual(['/api/vehicles/7/transfer', 'POST'])
    expect(JSON.parse(String(init!.body))).toEqual({ targetHubId: 2 })
  })

  it('explains that a vehicle on a trip cannot be transferred', { meta: { requirements: ['MT-33'] } }, async () => {
    mockHub([200, hub], [409, { message: 'Vehicle cannot be edited while reserved or in use: 7', fieldErrors: {} }])
    render(<HubPage id="1" />)
    await openTransfer()
    await userEvent.selectOptions(dialog().getByLabelText(/^Destination hub/), 'Jardim Botânico')
    await userEvent.click(dialog().getByRole('button', { name: 'Transfer' }))

    expect((await dialog().findByRole('alert')).textContent).toBe(
      "MT-CB-01 is reserved or in use, so it can't be transferred until the trip ends.",
    )
    expect(screen.getByRole('link', { name: 'MT-CB-01' })).toBeTruthy()
  })

  it('shows other transfer errors in the dialog', async () => {
    mockHub([200, hub], [404, { message: 'Hub not found: 2' }])
    render(<HubPage id="1" />)
    await openTransfer()
    await userEvent.selectOptions(dialog().getByLabelText(/^Destination hub/), 'Jardim Botânico')
    await userEvent.click(dialog().getByRole('button', { name: 'Transfer' }))

    expect((await dialog().findByRole('alert')).textContent).toBe('Hub not found: 2')
  })

  it('closes the dialog on cancel or Escape', async () => {
    mockHub([200, hub])
    render(<HubPage id="1" />)
    await openTransfer()
    await userEvent.click(dialog().getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('dialog')).toBeNull()

    await openTransfer()
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).toBeNull()
  })
})
