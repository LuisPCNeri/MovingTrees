// @vitest-environment jsdom
// mockApi answers GET /teams with Pruning · Central (3) and Cleaning · Botânico (4)
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { RulesPage } from './RulesPage'

const RULES = {
  id: 3,
  version: 3,
  effectiveAt: '2026-12-01T09:00:00Z',
  maxTripDurationMinutes: 120,
  minimumBatteryPercent: 25,
  pickupWindowMinutes: 15,
  hubMinimumOccupancy: 2,
  hubMaximumOccupancy: 5,
  depositAmount: 10,
  overtimeRatePerMinute: 0.5,
  availabilityTargetPercent: 90,
  restrictedVehicleTypes: [{ teamId: 3, vehicleTypeIds: [12] }],
}
const TYPES = [
  { id: 11, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 },
  { id: 12, name: 'Cargo Tricycle', batteryCapacity: 900, maxLoad: 150, autonomy: 35, municipalityId: 1 },
]

function open() {
  const fetch = mockApi((url, init) => {
    if (url === '/api/vehicle-types') return [200, TYPES]
    return init?.method === 'PUT'
      ? [200, { ...JSON.parse(String(init.body)), id: 4, version: 4, effectiveAt: '2026-12-13T12:00:00Z' }]
      : [200, RULES]
  })
  render(<RulesPage />)
  return fetch
}
const puts = (fetch: ReturnType<typeof mockApi>) =>
  apiCalls(fetch)
    .filter(([, init]) => init?.method === 'PUT')
    .map(([, init]) => JSON.parse(String(init?.body)))
const box = (type: string, team: string) => screen.getByRole<HTMLInputElement>('checkbox', { name: `Restrict ${type} for ${team}` })
async function setField(label: RegExp, value: string) {
  const input = await screen.findByLabelText(label)
  await userEvent.clear(input)
  if (value) await userEvent.type(input, value)
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('RulesPage', () => {
  it('fills the form with the version in force', async () => {
    open()

    expect(await screen.findByText(/Version 3 is in force since 1 Dec 2026 · 09:00\./)).toBeTruthy()
    expect((screen.getByLabelText(/^Maximum trip duration/) as HTMLInputElement).value).toBe('120')
    expect((screen.getByLabelText(/^Overtime rate per minute/) as HTMLInputElement).value).toBe('0.5')
  })

  it('shows a team by vehicle type matrix with the current restrictions ticked', async () => {
    open()

    await screen.findByRole('columnheader', { name: 'Cargo Tricycle' })
    expect(screen.getAllByRole('rowheader').map((h) => h.textContent)).toEqual(['Pruning · Central', 'Cleaning · Botânico'])
    expect(screen.getAllByRole('checkbox').map((c) => [c.getAttribute('aria-label'), (c as HTMLInputElement).checked])).toEqual([
      ['Restrict Cargo Bike for Pruning · Central', false],
      ['Restrict Cargo Tricycle for Pruning · Central', true],
      ['Restrict Cargo Bike for Cleaning · Botânico', false],
      ['Restrict Cargo Tricycle for Cleaning · Botânico', false],
    ])
  })

  it.each([
    [/^Maximum trip duration/, '0', 'Enter a whole number, 1 or more.'],
    [/^Minimum battery to reserve/, '120', 'Enter a whole number from 0 to 100.'],
    [/^Deposit/, '2.555', 'Enter an amount in euros, 0 or more, with up to 2 decimals.'],
    [/^Minimum vehicles per hub/, '8', 'Cannot be above the maximum.'],
  ])('does not save an invalid %s', async (label, value, message) => {
    const fetch = open()
    await setField(label, value)

    await userEvent.click(screen.getByRole('button', { name: 'Save rules' }))

    expect(screen.getByText(message)).toBeTruthy()
    expect(screen.getByLabelText(label).getAttribute('aria-invalid')).toBe('true')
    expect(puts(fetch)).toEqual([])
  })

  it('saves every rule with the ticked restrictions and confirms the new version', async () => {
    const fetch = open()
    await setField(/^Maximum trip duration/, '150')
    await setField(/^Maximum vehicles per hub/, '')
    await screen.findByRole('columnheader', { name: 'Cargo Tricycle' })
    await userEvent.click(box('Cargo Tricycle', 'Cleaning · Botânico'))

    await userEvent.click(screen.getByRole('button', { name: 'Save rules' }))

    expect((await screen.findByRole('status')).textContent).toBe('Rules saved. Version 4 is now in force.')
    expect(puts(fetch)).toEqual([
      {
        maxTripDurationMinutes: 150,
        minimumBatteryPercent: 25,
        pickupWindowMinutes: 15,
        hubMinimumOccupancy: 2,
        hubMaximumOccupancy: null,
        depositAmount: 10,
        overtimeRatePerMinute: 0.5,
        availabilityTargetPercent: 90,
        restrictedVehicleTypes: [
          { teamId: 3, vehicleTypeIds: [12] },
          { teamId: 4, vehicleTypeIds: [12] },
        ],
      },
    ])
  })

  it('shows field errors the server returns', async () => {
    mockApi((url, init) => {
      if (url === '/api/vehicle-types') return [200, TYPES]
      return init?.method === 'PUT'
        ? [400, { message: 'Validation failed', fieldErrors: { pickupWindowMinutes: 'must be greater than 0' } }]
        : [200, RULES]
    })
    render(<RulesPage />)

    await userEvent.click(await screen.findByRole('button', { name: 'Save rules' }))

    expect(await screen.findByText('must be greater than 0')).toBeTruthy()
  })
})
