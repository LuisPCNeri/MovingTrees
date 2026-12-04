// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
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
const counter = (label: string) => screen.getByRole('button', { name: new RegExp(`^${label}`) })

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('FleetDashboardPage', () => {
  it('counts the fleet in total and per status', async () => {
    const fetch = mockApi(() => [200, SUMMARY])
    render(<FleetDashboardPage />)

    expect((await screen.findByRole('button', { name: /^Total fleet/ })).textContent).toBe('Total fleet48')
    expect(['Available', 'Reserved', 'In use', 'Maintenance', 'Out of service'].map((l) => counter(l).textContent)).toEqual([
      'Available28',
      'Reserved8',
      'In use6',
      'Maintenance4',
      'Out of service2',
    ])
    expect(fetch.mock.calls[0][0]).toBe('/api/fleet/summary')
  })

  it('selects one status at a time, and the total clears it', async () => {
    mockApi(() => [200, SUMMARY])
    render(<FleetDashboardPage />)
    await screen.findByText('48')

    await userEvent.click(counter('Maintenance'))
    expect(counter('Maintenance').getAttribute('aria-pressed')).toBe('true')
    expect(counter('Total fleet').getAttribute('aria-pressed')).toBe('false')

    await userEvent.click(counter('Total fleet'))
    expect(counter('Maintenance').getAttribute('aria-pressed')).toBe('false')
  })

  it('shows dashes and an error when the counts cannot load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<FleetDashboardPage />)

    expect((await screen.findByRole('alert')).textContent).toBe('Could not load the fleet counts.')
    expect(counter('Total fleet').textContent).toBe('Total fleet—')
  })
})
