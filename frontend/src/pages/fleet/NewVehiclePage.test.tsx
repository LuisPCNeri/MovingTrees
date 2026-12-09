// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { NewVehiclePage } from './NewVehiclePage'

const cargo = { id: 3, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }
const HUBS = [{ id: 1, name: 'parque-central' }]

// GET /hubs and GET /vehicle-types answer the options, the POST /vehicles reply comes from `saved`
const mockRegister = (saved: [number, unknown] = [201, {}], lists: { types?: [number, unknown]; hubs?: [number, unknown] } = {}) =>
  mockApi((url) => {
    if (url === '/api/hubs') return lists.hubs ?? [200, HUBS]
    if (url === '/api/vehicle-types') return lists.types ?? [200, [cargo]]
    return saved
  })

async function fillAndSave() {
  await userEvent.type(screen.getByLabelText(/^Serial number/), ' MT-049 ')
  await screen.findByRole('option', { name: 'Urban Cargo 500' })
  await userEvent.selectOptions(screen.getByLabelText(/^Type/), 'Urban Cargo 500')
  await userEvent.selectOptions(screen.getByLabelText(/^Initial hub/), 'parque-central')
  await userEvent.click(screen.getByRole('button', { name: 'Save vehicle' }))
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('NewVehiclePage', () => {
  it('offers the municipality types and hubs', async () => {
    mockRegister()
    render(<NewVehiclePage />)

    await screen.findByRole('option', { name: 'Urban Cargo 500' })
    expect(await within(screen.getByLabelText(/^Initial hub/)).findByRole('option', { name: 'parque-central' })).toBeTruthy()
  })

  it('flags every empty required field', async () => {
    mockRegister()
    render(<NewVehiclePage />)

    await userEvent.type(screen.getByLabelText(/^Serial number/), '   ')
    await userEvent.click(screen.getByRole('button', { name: 'Save vehicle' }))

    const summary = within(screen.getByRole('alert'))
    for (const message of ['Enter the serial number.', 'Choose a vehicle type.', 'Choose the hub where the vehicle starts.']) {
      expect(summary.getByText(message)).toBeTruthy()
      expect(screen.getAllByText(message)).toHaveLength(2)
    }
    expect(screen.getByLabelText(/^Serial number/).getAttribute('aria-invalid')).toBe('true')
  })

  it('clears the error of a field once it is changed', async () => {
    mockRegister()
    render(<NewVehiclePage />)
    await userEvent.click(screen.getByRole('button', { name: 'Save vehicle' }))

    await userEvent.selectOptions(screen.getByLabelText(/^Initial hub/), 'parque-central')

    expect(screen.queryByText('Choose the hub where the vehicle starts.')).toBeNull()
    expect(screen.getByLabelText(/^Initial hub/).getAttribute('aria-invalid')).toBe('false')
    expect(screen.getAllByText('Enter the serial number.')).toHaveLength(2)
  })

  it('offers the municipality hubs once they load', async () => {
    const fetch = mockRegister()
    render(<NewVehiclePage />)
    expect(screen.getByRole('option', { name: 'Loading hubs…' })).toBeTruthy()
    expect(await screen.findByRole('option', { name: 'Select a hub' })).toBeTruthy()
    expect(fetch.mock.calls.map(([url]) => url)).toContain('/api/hubs')
  })

  it('says when the hubs cannot load', async () => {
    mockRegister(undefined, { hubs: [500, {}] })
    render(<NewVehiclePage />)
    expect(await screen.findByText('Could not load hubs.')).toBeTruthy()
  })

  it('says when the types cannot load', async () => {
    mockRegister(undefined, { types: [500, {}] })
    render(<NewVehiclePage />)
    expect(await screen.findByText('Could not load vehicle types.')).toBeTruthy()
  })

  it('registers the vehicle and goes back to the list', async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    const fetch = mockRegister([201, {}])
    render(<NewVehiclePage />)
    await fillAndSave()

    await vi.waitFor(() => expect(assign).toHaveBeenCalledWith('/fleet/vehicles'))
    const [url, init] = fetch.mock.calls.find(([, i]) => i?.method === 'POST')!
    expect(url).toBe('/api/vehicles')
    expect(JSON.parse(String(init!.body))).toEqual({ uniqueSerial: 'MT-049', vehicleTypeId: 3, hubId: 1 })
  })

  it('names a duplicate serial number on the field and in the summary', async () => {
    mockRegister([409, { message: 'Vehicle serial already exists: MT-049', fieldErrors: { uniqueSerial: 'must be unique' } }])
    render(<NewVehiclePage />)
    await fillAndSave()

    const summary = await screen.findByRole('alert')
    expect(within(summary).getByText('This serial number is already in use.')).toBeTruthy()
    expect(screen.getAllByText('This serial number is already in use.')).toHaveLength(2)

    await userEvent.click(screen.getByRole('button', { name: 'Correct values' }))
    expect(document.activeElement).toBe(screen.getByLabelText(/^Serial number/))
  })

  it('shows the field errors the server returns', async () => {
    mockRegister([
      400,
      {
        message: "Hub must belong to the operator's municipality",
        fieldErrors: { hubId: "Hub must belong to the operator's municipality" },
      },
    ])
    render(<NewVehiclePage />)
    await fillAndSave()

    expect(await screen.findAllByText("Hub must belong to the operator's municipality")).toHaveLength(2)
    expect(screen.getByLabelText(/^Initial hub/).getAttribute('aria-invalid')).toBe('true')
  })

  it('shows other failures without highlighting fields', async () => {
    mockRegister([500, { message: 'Server error' }])
    render(<NewVehiclePage />)
    await fillAndSave()

    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
    expect(screen.queryByText('Vehicle not saved')).toBeNull()
    expect(screen.getByRole('button', { name: 'Save vehicle' })).toHaveProperty('disabled', false)
  })
})
