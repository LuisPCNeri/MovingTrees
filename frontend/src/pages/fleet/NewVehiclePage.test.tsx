// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { NewVehiclePage } from './NewVehiclePage'

const cargo = { id: 3, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }
const HUBS = [{ id: 1, name: 'parque-central' }]

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('NewVehiclePage', () => {
  it('offers the municipality types and the given hubs', async () => {
    mockApi(() => [200, [cargo]])
    render(<NewVehiclePage hubs={HUBS} />)

    await screen.findByRole('option', { name: 'Urban Cargo 500' })
    expect(within(screen.getByLabelText(/^Initial hub/)).getByRole('option', { name: 'parque-central' })).toBeTruthy()
  })

  it('flags every empty required field', async () => {
    mockApi(() => [200, [cargo]])
    render(<NewVehiclePage hubs={HUBS} />)

    await userEvent.type(screen.getByLabelText(/^Serial number/), '   ')
    await userEvent.click(screen.getByRole('button', { name: 'Save vehicle' }))

    expect(screen.getByText('Enter the serial number.')).toBeTruthy()
    expect(screen.getByText('Choose a vehicle type.')).toBeTruthy()
    expect(screen.getByText('Choose the hub where the vehicle starts.')).toBeTruthy()
    expect(screen.getByLabelText(/^Serial number/).getAttribute('aria-invalid')).toBe('true')
  })

  it('says when hubs are not available yet', () => {
    mockApi(() => [200, [cargo]])
    render(<NewVehiclePage />)
    expect(screen.getByRole('option', { name: 'Hubs are not available yet' })).toBeTruthy()
  })

  it('says when the types cannot load', async () => {
    mockApi(() => [500, {}])
    render(<NewVehiclePage hubs={HUBS} />)
    expect(await screen.findByText('Could not load vehicle types.')).toBeTruthy()
  })
})
