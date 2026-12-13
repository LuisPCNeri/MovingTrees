// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BIKE, callsTo, mockFleet, pageOf } from '../../test/fleet'
import { FleetDashboardPage } from './FleetDashboardPage'

const SUMMARY = {
  counts: [
    { status: 'AVAILABLE', count: 28 },
    { status: 'RESERVED', count: 8 },
    { status: 'IN_USE', count: 6 },
    { status: 'MAINTENANCE', count: 4 },
    { status: 'OUT_OF_SERVICE', count: 2 },
  ],
}
type Reply = [number, unknown]
// GET /fleet/summary answers `summary`, GET /vehicles answers `vehicles`
const mockDashboard = (summary: Reply = [200, SUMMARY], vehicles: Reply = [200, pageOf([BIKE])]) =>
  mockFleet((url) => (url.startsWith('/api/fleet/summary') ? summary : vehicles))
const counter = (label: string) => screen.getByRole('button', { name: new RegExp(`^${label}`) })

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('FleetDashboardPage', () => {
  it('counts the fleet in total and per status', async () => {
    mockDashboard()
    render(<FleetDashboardPage />)

    expect((await screen.findByRole('button', { name: /^Total fleet/ })).textContent).toBe('Total fleet48')
    expect(['Available', 'Reserved', 'In use', 'Maintenance', 'Out of service'].map((l) => counter(l).textContent)).toEqual([
      'Available28',
      'Reserved8',
      'In use6',
      'Maintenance4',
      'Out of service2',
    ])
  })

  it('lists the vehicles of the status picked on a counter, and the total shows them all again', async () => {
    const fetch = mockDashboard()
    render(<FleetDashboardPage />)
    await screen.findByText('MT-024')

    await userEvent.click(counter('Maintenance'))
    expect(counter('Maintenance').getAttribute('aria-pressed')).toBe('true')
    expect((screen.getByLabelText('Status') as HTMLSelectElement).value).toBe('MAINTENANCE')
    await vi.waitFor(() => expect(callsTo(fetch, '/api/vehicles').at(-1)).toBe('/api/vehicles?status=MAINTENANCE&page=0&size=20'))

    await userEvent.click(counter('Total fleet'))
    expect(counter('Maintenance').getAttribute('aria-pressed')).toBe('false')
    await vi.waitFor(() => expect(callsTo(fetch, '/api/vehicles').at(-1)).toBe('/api/vehicles?page=0&size=20'))
  })

  it('counts and lists only the chosen hub', async () => {
    const fetch = mockDashboard()
    render(<FleetDashboardPage />)
    await screen.findByRole('option', { name: 'Parque Central' })

    fireEvent.change(screen.getByLabelText('Hub'), { target: { value: '2' } })

    await vi.waitFor(() => expect(callsTo(fetch, '/api/fleet/summary')).toEqual(['/api/fleet/summary', '/api/fleet/summary?hubId=2']))
    expect(callsTo(fetch, '/api/vehicles').at(-1)).toBe('/api/vehicles?hubId=2&page=0&size=20')
  })

  it('notes that the counters ignore the type filter', async () => {
    const fetch = mockDashboard()
    render(<FleetDashboardPage />)
    await screen.findByRole('option', { name: 'Urban Cargo 500' })

    fireEvent.change(screen.getByLabelText('Type'), { target: { value: '3' } })

    expect(screen.getByText('Counters include every vehicle type.')).toBeTruthy()
    expect(callsTo(fetch, '/api/fleet/summary')).toHaveLength(1)
  })

  it('says when no vehicle matches', async () => {
    mockDashboard(undefined, [200, pageOf([])])
    render(<FleetDashboardPage />)
    expect(await screen.findByText('No vehicles found.')).toBeTruthy()
  })

  it('shows dashes and an error when the counts cannot load', async () => {
    mockDashboard([500, { message: 'Server error' }])
    render(<FleetDashboardPage />)

    expect((await screen.findByRole('alert')).textContent).toBe('Could not load the fleet counts.')
    expect(counter('Total fleet').textContent).toBe('Total fleet—')
  })

  it.each([
    ['INSUFFICIENT_BATTERY', 'Low battery'],
    ['ACTIVE_FAULT', 'Fault'],
    ['OPEN_MAINTENANCE_TICKET', 'Open ticket'],
  ])('shows a %s badge on a vehicle that cannot be booked', async (reason, label) => {
    mockDashboard(undefined, [200, pageOf([{ ...BIKE, status: 'AVAILABLE', unavailableReasons: [reason] }])])
    render(<FleetDashboardPage />)

    const row = (await screen.findByRole('link', { name: 'MT-024' })).closest('tr')!
    expect(row.lastElementChild!.textContent).toBe(`Available${label}`)
  })

  it('shows every reason on a vehicle with several, and none on a bookable one', async () => {
    const blocked = { ...BIKE, unavailableReasons: ['INSUFFICIENT_BATTERY', 'ACTIVE_FAULT'] }
    mockDashboard(undefined, [200, pageOf([blocked, { ...BIKE, id: 2, uniqueSerial: 'MT-025', status: 'AVAILABLE' }])])
    render(<FleetDashboardPage />)

    const cell = async (code: string) => (await screen.findByRole('link', { name: code })).closest('tr')!.lastElementChild!.textContent
    expect(await cell('MT-024')).toBe('ReservedLow batteryFault')
    expect(await cell('MT-025')).toBe('Available')
  })
})
