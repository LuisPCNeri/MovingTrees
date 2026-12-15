// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { MaintenancePage } from './MaintenancePage'

const NOW = new Date('2026-12-13T12:00:00Z')
const ticket = (id: number, deadline: string, status = 'OPEN', severity = 'HIGH') => ({
  id,
  vehicleId: 7,
  vehicleSerial: 'MT-EB-07',
  type: 'motor_overheat',
  severity,
  deadline,
  assigneeId: null,
  status,
  source: 'TELEMETRY',
  createdAt: '2026-12-12T08:00:00Z',
  closedAt: null,
})
const TICKETS = [
  ticket(1, '2026-12-13T10:00:00Z'),
  ticket(2, '2026-12-13T18:00:00Z', 'IN_PROGRESS', 'CRITICAL'),
  ticket(3, '2026-12-16T12:00:00Z', 'OPEN', 'LOW'),
  ticket(4, '2026-12-10T12:00:00Z', 'CLOSED', 'MEDIUM'),
]
const page = (content: unknown[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })

/** Renders the page at NOW; deadlines are judged against that time. */
function open(content: unknown[] = TICKETS) {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(NOW)
  const fetch = mockApi(() => [200, page(content)])
  render(<MaintenancePage />)
  return fetch
}
const row = async (id: number) => (await screen.findByText(`#${id}`)).closest('tr')!
const lastQuery = (fetch: ReturnType<typeof mockApi>) => new URL(String(apiCalls(fetch).at(-1)?.[0]), 'http://x').searchParams

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('MaintenancePage', () => {
  it('lists the tickets with vehicle, fault, severity, status and deadline', async () => {
    open()

    const cells = [...(await row(2)).querySelectorAll('td')].map((c) => c.textContent)
    expect(cells).toEqual(['#2', 'MT-EB-07', 'Motor overheatAutomatic', 'Critical', 'In progress', '13 Dec 2026 · 18:00Due soon'])
    expect(screen.getAllByRole('link', { name: 'MT-EB-07' })[0].getAttribute('href')).toBe('/fleet/vehicles/7')
  })

  it.each([
    ['TELEMETRY', 'motor_overheat', 'Motor overheatAutomatic'],
    ['FIELD_REPORT', 'other', 'OtherField report'],
    ['MANUAL', 'brake_failure', 'Brake failure'],
  ])('tags the source of a %s ticket', async (source, type, fault) => {
    open([{ ...ticket(5, '2026-12-14T12:00:00Z'), type, source }])

    expect((await row(5)).querySelectorAll('td')[2].textContent).toBe(fault)
  })

  it('highlights overdue open tickets but not closed ones', async () => {
    open()

    expect((await row(1)).className).toContain('bg-red-50')
    expect((await row(1)).textContent).toContain('Overdue')
    expect((await row(4)).className).not.toContain('bg-red-50')
    expect((await row(4)).textContent).not.toMatch(/Overdue|Due soon/)
    expect((await row(3)).textContent).not.toMatch(/Overdue|Due soon/)
  })

  it.each([
    ['Status', 'In progress', 'status', 'IN_PROGRESS'],
    ['Severity', 'Critical', 'severity', 'CRITICAL'],
    ['Deadline', 'Overdue only', 'overdue', 'true'],
  ])('filters by %s', async (label, option, param, value) => {
    const fetch = open()
    await row(1)
    vi.useRealTimers()

    await userEvent.selectOptions(screen.getByLabelText(label), option)

    await vi.waitFor(() => expect(lastQuery(fetch).get(param)).toBe(value))
    expect(lastQuery(fetch).get('page')).toBe('0')
  })

  it('says so when no tickets match', async () => {
    open([])

    expect(await screen.findByText('No tickets match these filters.')).toBeTruthy()
  })
})
