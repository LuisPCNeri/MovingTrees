// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { VehicleTypesPage } from './VehicleTypesPage'

const bike = { id: 1, name: 'Electric cargo bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }

type Reply = [number, unknown]
// GET /vehicle-types answers `list`, a POST, PUT or DELETE answers `saved`
const mockTypes = (list: Reply, saved: Reply = [200, bike]) => mockApi((_, init) => (init?.method ? saved : list))
const writes = (fetch: ReturnType<typeof mockApi>) => fetch.mock.calls.filter(([, init]) => init?.method)
const dialog = () => within(screen.getByRole('dialog'))

async function fill(fields: Record<string, string>) {
  for (const [label, value] of Object.entries(fields)) {
    const input = dialog().getByLabelText(new RegExp(`^${label}`))
    await userEvent.clear(input)
    if (value) await userEvent.type(input, value)
  }
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('VehicleTypesPage', () => {
  it('lists each vehicle type with its battery, load and range', async () => {
    const fetch = mockTypes([200, [bike]])
    render(<VehicleTypesPage />)

    const table = await screen.findByRole('table')
    expect(within(table).getAllByRole('row')[1].textContent).toBe('Electric cargo bike500 Wh80 kg50 kmEditDelete')
    expect(screen.getByText('1 records')).toBeTruthy()
    expect(fetch.mock.calls[0][0]).toBe('/api/vehicle-types')
  })

  it('says when there are no vehicle types', async () => {
    mockTypes([200, []])
    render(<VehicleTypesPage />)
    expect(await screen.findByText('No vehicle types yet.')).toBeTruthy()
  })

  it('shows the error when the list cannot load', async () => {
    mockTypes([500, { message: 'Server error' }])
    render(<VehicleTypesPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('flags empty and non-positive fields and sends nothing', async () => {
    const fetch = mockTypes([200, []])
    render(<VehicleTypesPage />)
    await userEvent.click(screen.getByRole('button', { name: 'New type' }))
    await fill({ 'Battery capacity': '0', 'Maximum load': '-5', Range: '12.5' })
    await userEvent.click(dialog().getByRole('button', { name: 'Create type' }))

    for (const message of [
      'Enter the type name.',
      'Enter the battery capacity in Wh, as a whole number above 0.',
      'Enter the maximum load in kg, as a whole number above 0.',
      'Enter the range in km, as a whole number above 0.',
    ])
      expect(dialog().getByText(message)).toBeTruthy()
    expect(dialog().getByLabelText(/^Name/).getAttribute('aria-invalid')).toBe('true')
    expect(writes(fetch)).toEqual([])
  })

  it('creates a type, closes the dialog and reloads the list', { meta: { requirements: ['MT-31'] } }, async () => {
    const fetch = mockTypes([200, []], [201, bike])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'New type' }))
    await fill({ Name: ' Electric cargo bike ', 'Battery capacity': '500', 'Maximum load': '80', Range: '50' })
    await userEvent.click(dialog().getByRole('button', { name: 'Create type' }))

    await vi.waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    const [[url, init]] = writes(fetch)
    expect([url, init!.method]).toEqual(['/api/vehicle-types', 'POST'])
    expect(JSON.parse(String(init!.body))).toEqual({ name: 'Electric cargo bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 })
    expect(fetch.mock.calls.filter(([, i]) => !i?.method)).toHaveLength(2)
  })

  it('edits a type starting from its current values', { meta: { requirements: ['MT-31'] } }, async () => {
    const fetch = mockTypes([200, [bike]])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Edit Electric cargo bike' }))

    expect(dialog().getByRole('heading').textContent).toBe('Edit Electric cargo bike')
    expect(dialog().getByLabelText(/^Battery capacity/)).toHaveProperty('value', '500')
    await fill({ 'Maximum load': '100' })
    await userEvent.click(dialog().getByRole('button', { name: 'Save changes' }))

    await vi.waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    const [[url, init]] = writes(fetch)
    expect([url, init!.method]).toEqual(['/api/vehicle-types/1', 'PUT'])
    expect(JSON.parse(String(init!.body))).toEqual({ name: 'Electric cargo bike', batteryCapacity: 500, maxLoad: 100, autonomy: 50 })
  })

  it('names a duplicate type name and keeps the dialog open', { meta: { requirements: ['MT-31'] } }, async () => {
    mockTypes([200, [bike]], [409, { message: 'Vehicle type name already exists', fieldErrors: { name: 'must be unique' } }])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Edit Electric cargo bike' }))
    await userEvent.click(dialog().getByRole('button', { name: 'Save changes' }))

    expect(await dialog().findByText('A vehicle type with this name already exists.')).toBeTruthy()
    expect(dialog().getByRole('button', { name: 'Save changes' })).toHaveProperty('disabled', false)
  })

  it('shows other save failures in the dialog', async () => {
    mockTypes([200, [bike]], [500, { message: 'Server error' }])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Edit Electric cargo bike' }))
    await userEvent.click(dialog().getByRole('button', { name: 'Save changes' }))

    expect((await dialog().findByRole('alert')).textContent).toBe('Server error')
  })

  it('closes the dialog without saving on cancel or Escape', async () => {
    const fetch = mockTypes([200, [bike]])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'New type' }))
    await userEvent.click(dialog().getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('dialog')).toBeNull()

    await userEvent.click(screen.getByRole('button', { name: 'New type' }))
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(writes(fetch)).toEqual([])
  })

  it('deletes a type only after it is confirmed', { meta: { requirements: ['MT-31'] } }, async () => {
    const fetch = mockApi((_, init) => (init?.method ? Promise.resolve(new Response(null, { status: 204 })) : [200, [bike]]))
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Electric cargo bike' }))

    const confirm = screen.getByRole('alertdialog')
    expect(confirm.textContent).toContain('Delete Electric cargo bike from the catalogue?')
    expect(writes(fetch)).toEqual([])

    await userEvent.click(within(confirm).getByRole('button', { name: 'Yes, delete' }))
    await vi.waitFor(() => expect(fetch.mock.calls.filter(([, i]) => !i?.method)).toHaveLength(2))
    const [[url, init]] = writes(fetch)
    expect([url, init!.method]).toEqual(['/api/vehicle-types/1', 'DELETE'])
    expect(screen.queryByRole('alertdialog')).toBeNull()
  })

  it('keeps the type when the deletion is cancelled', async () => {
    const fetch = mockTypes([200, [bike]])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Electric cargo bike' }))
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(writes(fetch)).toEqual([])
  })

  it('explains that a type still used by vehicles cannot be deleted', { meta: { requirements: ['MT-31'] } }, async () => {
    mockTypes([200, [bike]], [409, { message: 'Vehicle type is in use and cannot be deleted', fieldErrors: {} }])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Electric cargo bike' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, delete' }))

    expect((await screen.findByRole('alert')).textContent).toBe("Electric cargo bike is still used by vehicles, so it can't be deleted.")
    expect(screen.getByText('Electric cargo bike')).toBeTruthy()
  })

  it('shows other delete failures as they come', async () => {
    mockTypes([200, [bike]], [500, { message: 'Server error' }])
    render(<VehicleTypesPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Delete Electric cargo bike' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, delete' }))

    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
