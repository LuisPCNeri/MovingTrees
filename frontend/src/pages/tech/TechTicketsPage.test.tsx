// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { apiCalls, mockApi } from '../../test/mockApi'
import { TechTicketsPage } from './TechTicketsPage'

const ticket = (id: number, type: string, severity: string, deadline: string, status = 'OPEN') => ({
  id,
  type,
  severity,
  deadline,
  status,
  vehicleId: id + 10,
  vehicleSerial: `MT-CB-0${id}`,
  hubId: 1,
  hubName: 'Parque Central',
})

function open(tickets: unknown[]) {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-13T12:00:00Z'))
  const fetch = mockApi(() => [200, tickets])
  render(<TechTicketsPage />)
  return fetch
}

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('TechTicketsPage', () => {
  it("lists the technician's tickets in the backend's urgency order", async () => {
    const fetch = open([
      ticket(3, 'brake_failure', 'CRITICAL', '2026-12-13T11:00:00Z'),
      ticket(1, 'gps_failure', 'HIGH', '2026-12-13T18:00:00Z', 'IN_PROGRESS'),
      { ...ticket(2, 'lock_failure', 'LOW', '2026-12-16T12:00:00Z'), hubId: null, hubName: null },
    ])

    const cards = within(await screen.findByRole('list', { name: 'Assigned tickets' })).getAllByRole('listitem')
    expect(cards.map((c) => c.textContent)).toEqual([
      'Critical · Open · #3Brake failure on MT-CB-03Parque CentralRepair by 13 Dec 2026 · 11:00Overdue',
      'High · In progress · #1GPS failure on MT-CB-01Parque CentralRepair by 13 Dec 2026 · 18:00Due soon',
      'Low · Open · #2Lock failure on MT-CB-02Not at a hubRepair by 16 Dec 2026 · 12:00',
    ])
    expect(apiCalls(fetch).map(([url]) => url)).toEqual(['/api/technician/tickets'])
  })

  it('says there are no assigned repairs', async () => {
    open([])

    expect(await screen.findByText('No assigned repairs. New tickets assigned to you will show up here.')).toBeTruthy()
    expect(screen.queryByRole('list', { name: 'Assigned tickets' })).toBeNull()
  })

  it('shows why the list could not load', async () => {
    mockApi(() => [500, { message: 'Could not load your tickets' }])
    render(<TechTicketsPage />)

    expect((await screen.findByRole('alert')).textContent).toBe('Could not load your tickets')
  })
})
