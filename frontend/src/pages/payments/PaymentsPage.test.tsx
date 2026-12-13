// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { PaymentsPage } from './PaymentsPage'

const entry = (id: number, type: string, amount: number, teamName = 'Pruning · Central') => ({
  id,
  teamId: 3,
  teamName,
  workerId: 8,
  workerName: 'Paulo Silva',
  vehicleId: 12,
  vehicleSerial: 'MT-EB-12',
  date: '2026-12-09T12:30:00Z',
  type,
  amount,
  testTransaction: true,
})
const page = (content: unknown[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })
const ENTRIES = [entry(1, 'OVERTIME_CHARGE', 2.5), entry(2, 'DEPOSIT_RELEASE', -10), entry(3, 'DEPOSIT_HOLD', 10)]

function open(content: unknown[] = ENTRIES) {
  const fetch = mockApi(() => [200, page(content)])
  render(<PaymentsPage />)
  return fetch
}
const lastQuery = (fetch: ReturnType<typeof mockApi>) => new URL(String(apiCalls(fetch).at(-1)?.[0]), 'http://x').searchParams

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('PaymentsPage', () => {
  it('lists the movements with date, team, worker, vehicle, type and amount', async () => {
    open()

    const rows = await screen.findAllByRole('row')
    expect(
      within(rows[0])
        .getAllByRole('columnheader')
        .map((c) => c.textContent),
    ).toEqual(['Date', 'Team', 'Worker', 'Vehicle', 'Type', 'Amount'])
    expect(rows.slice(1).map((r) => [...r.querySelectorAll('td')].map((c) => c.textContent))).toEqual([
      ['9 Dec 2026 · 12:30', 'Pruning · Central', 'Paulo Silva', 'MT-EB-12', 'Overtime', '€2.50Test'],
      ['9 Dec 2026 · 12:30', 'Pruning · Central', 'Paulo Silva', 'MT-EB-12', 'Deposit released', '-€10.00Test'],
      ['9 Dec 2026 · 12:30', 'Pruning · Central', 'Paulo Silva', 'MT-EB-12', 'Deposit held', '€10.00Test'],
    ])
    expect(screen.getByText('3 records')).toBeTruthy()
  })

  it('filters by team', async () => {
    const fetch = open()
    await screen.findByRole('option', { name: 'Cleaning · Botânico' })

    await userEvent.selectOptions(screen.getByLabelText('Team'), 'Cleaning · Botânico')

    await vi.waitFor(() => expect(lastQuery(fetch).get('teamId')).toBe('4'))
  })

  it('filters by a period that includes the whole last day', async () => {
    const fetch = open()
    await screen.findAllByRole('row')

    await userEvent.type(screen.getByLabelText('From'), '2026-12-01')
    await userEvent.type(screen.getByLabelText('To'), '2026-12-09')

    await vi.waitFor(() => expect(lastQuery(fetch).get('to')).toBe(new Date('2026-12-10T00:00').toISOString()))
    expect(lastQuery(fetch).get('from')).toBe(new Date('2026-12-01T00:00').toISOString())
  })

  it('does not search when the period ends before it starts', async () => {
    const fetch = open()
    await screen.findAllByRole('row')
    await userEvent.type(screen.getByLabelText('From'), '2026-12-09')
    const calls = apiCalls(fetch).length

    await userEvent.type(screen.getByLabelText('To'), '2026-12-01')

    expect(screen.getByText('Choose a date on or after the start.')).toBeTruthy()
    expect(screen.queryByRole('table')).toBeNull()
    expect(apiCalls(fetch).length).toBe(calls)
  })

  it('links to the deposit and overtime settings', async () => {
    open()

    expect((await screen.findByRole('link', { name: 'Payment settings' })).getAttribute('href')).toBe('/admin/payments/config')
  })

  it('says so when no payments match', async () => {
    open([])

    expect(await screen.findByText('No payments for these filters.')).toBeTruthy()
  })
})
