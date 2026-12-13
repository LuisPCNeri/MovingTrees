// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { VehiclePage } from './VehiclePage'

const bike = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  status: 'AVAILABLE',
  active: true,
  hub: { id: 1, name: 'parque-central' },
  type: { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
  municipality: { id: 1, name: 'Aveiro' },
  unavailableReasons: [],
}

const cargo = { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }
const HUBS = [
  { id: 1, name: 'parque-central' },
  { id: 2, name: 'jardim-botanico' },
]

type Reply = [number, unknown]
// GET /vehicle-types and GET /hubs answer the options, GET /vehicles/7 answers `vehicle`, a PUT or DELETE answers `done`
const mockVehicle = (vehicle: Reply, done: Reply = [200, {}]) =>
  mockApi((url, init) =>
    url === '/api/vehicle-types' ? [200, [cargo]] : url === '/api/hubs' ? [200, HUBS] : init?.method ? done : vehicle,
  )
const save = () => userEvent.click(screen.getByRole('button', { name: 'Save changes' }))

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehiclePage', () => {
  it('shows the vehicle with its status and type details', async () => {
    const fetch = mockVehicle([200, bike])
    render(<VehiclePage id="7" />)

    expect(await screen.findByRole('heading', { level: 1, name: 'MT-CB-01' })).toBeTruthy()
    expect(within(screen.getByRole('heading', { level: 1 }).parentElement!).getByText('Available')).toBeTruthy()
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

  it('shows a vehicle without a hub and offers the hubs to place it', async () => {
    mockVehicle([200, { ...bike, hub: null }])
    render(<VehiclePage id="7" />)

    expect(await screen.findByText('No hub')).toBeTruthy()
    const hub = screen.getByLabelText(/^Hub/) as HTMLSelectElement
    expect(await within(hub).findByRole('option', { name: 'jardim-botanico' })).toBeTruthy()
    expect(hub.value).toBe('')
  })

  it('lets an edited vehicle move to another hub', async () => {
    const fetch = mockVehicle([200, bike], [200, { ...bike, hub: HUBS[1] }])
    render(<VehiclePage id="7" />)
    const hub = await screen.findByLabelText(/^Hub/)
    await within(hub).findByRole('option', { name: 'jardim-botanico' })

    await userEvent.selectOptions(hub, 'jardim-botanico')
    await save()

    const put = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')!
    expect(JSON.parse(String(put[1]!.body))).toMatchObject({ hubId: 2 })
    expect(await screen.findByText('Changes saved.')).toBeTruthy()
  })

  it('marks a deactivated vehicle next to its status', async () => {
    mockVehicle([200, { ...bike, active: false }])
    render(<VehiclePage id="7" />)
    const header = (await screen.findByRole('heading', { level: 1 })).parentElement!
    expect(within(header).getByText('Deactivated')).toBeTruthy()
  })

  it('says when the vehicle does not exist', async () => {
    mockVehicle([404, { message: 'Vehicle not found: 99' }])
    render(<VehiclePage id="99" />)

    expect((await screen.findByRole('alert')).textContent).toBe('This vehicle does not exist or was removed.')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Vehicle not found')
  })

  it('shows other load errors as they come', async () => {
    mockVehicle([500, { message: 'Server error' }])
    render(<VehiclePage id="7" />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('saves the edited vehicle and shows its new status', async () => {
    const fetch = mockVehicle([200, bike], [200, { ...bike, uniqueSerial: 'MT-CB-02', status: 'MAINTENANCE' }])
    render(<VehiclePage id="7" />)
    await screen.findByRole('option', { name: 'Cargo Bike' })

    const serial = screen.getByLabelText(/^Serial number/)
    await userEvent.clear(serial)
    await userEvent.type(serial, 'MT-CB-02')
    await userEvent.selectOptions(screen.getByLabelText(/^Status/), 'Maintenance')
    await save()

    expect(await screen.findByText('Changes saved.')).toBeTruthy()
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('MT-CB-02')
    const [url, init] = fetch.mock.calls.find(([, i]) => i?.method === 'PUT')!
    expect(url).toBe('/api/vehicles/7')
    expect(JSON.parse(String(init!.body))).toEqual({ uniqueSerial: 'MT-CB-02', vehicleTypeId: 3, hubId: 1, status: 'MAINTENANCE' })
  })

  it.each(['RESERVED', 'IN_USE'])('blocks editing while the vehicle is %s', async (status) => {
    mockVehicle([200, { ...bike, status }])
    render(<VehiclePage id="7" />)

    expect((await screen.findByRole('status')).textContent).toContain("can't be edited until the trip ends")
    expect(screen.getByLabelText(/^Serial number/).matches(':disabled')).toBe(true)
    expect(screen.getByRole('button', { name: 'Save changes' })).toHaveProperty('disabled', true)
    expect(screen.getByRole('button', { name: 'Remove vehicle' })).toHaveProperty('disabled', true)
  })

  it('names a duplicate serial number', async () => {
    mockVehicle([200, bike], [409, { message: 'Vehicle serial already exists', fieldErrors: { uniqueSerial: 'must be unique' } }])
    render(<VehiclePage id="7" />)
    await screen.findByRole('option', { name: 'Cargo Bike' })
    await save()

    expect(await screen.findAllByText('This serial number is already in use.')).toHaveLength(2)
  })

  it('shows a refused edit without highlighting fields', async () => {
    mockVehicle([200, bike], [409, { message: 'Vehicle cannot be edited while reserved or in use: 7', fieldErrors: {} }])
    render(<VehiclePage id="7" />)
    await screen.findByRole('option', { name: 'Cargo Bike' })
    await save()

    expect((await screen.findByRole('alert')).textContent).toBe('Vehicle cannot be edited while reserved or in use: 7')
    expect(screen.queryByText('Vehicle not saved')).toBeNull()
    expect(screen.getByLabelText(/^Serial number/).getAttribute('aria-invalid')).toBe('false')
  })

  it('removes the vehicle only after it is confirmed', async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    // a 204 can't carry a JSON body, so the DELETE gets an empty response
    const fetch = mockApi((url, init) =>
      init?.method === 'DELETE'
        ? Promise.resolve(new Response(null, { status: 204 }))
        : [200, url === '/api/vehicle-types' ? [cargo] : url === '/api/hubs' ? HUBS : bike],
    )
    render(<VehiclePage id="7" />)

    await userEvent.click(await screen.findByRole('button', { name: 'Remove vehicle' }))
    const confirm = screen.getByRole('alertdialog')
    expect(confirm.textContent).toContain('Remove MT-CB-01 from the fleet?')
    expect(fetch.mock.calls.some(([, i]) => i?.method === 'DELETE')).toBe(false)

    await userEvent.click(within(confirm).getByRole('button', { name: 'Yes, remove' }))
    await vi.waitFor(() => expect(assign).toHaveBeenCalledWith('/fleet/vehicles'))
    expect(fetch.mock.calls.find(([, i]) => i?.method === 'DELETE')![0]).toBe('/api/vehicles/7')
  })

  it('keeps the vehicle when the removal is cancelled', async () => {
    const fetch = mockVehicle([200, bike])
    render(<VehiclePage id="7" />)

    await userEvent.click(await screen.findByRole('button', { name: 'Remove vehicle' }))
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(fetch.mock.calls.some(([, i]) => i?.method === 'DELETE')).toBe(false)
  })

  it('explains a removal refused because of a trip', async () => {
    mockVehicle([200, bike], [409, { message: 'Vehicle cannot be edited while reserved or in use: 7', fieldErrors: {} }])
    render(<VehiclePage id="7" />)

    await userEvent.click(await screen.findByRole('button', { name: 'Remove vehicle' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, remove' }))

    expect((await screen.findByRole('alert')).textContent).toBe(
      "This vehicle is reserved or in use, so it can't be removed until the trip ends.",
    )
  })
})
