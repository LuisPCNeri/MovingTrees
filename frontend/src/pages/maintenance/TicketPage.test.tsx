// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { TicketPage } from './TicketPage'

const TECHNICIANS = [
  { id: 5, name: 'Pedro Santos', username: 'pedro', teamId: 1 },
  { id: 6, name: 'Rui Costa', username: 'rui', teamId: 1 },
]
const ticket = (status: string, assigneeId: number | null = null) => ({
  id: 12,
  vehicleId: 3,
  vehicleSerial: 'MT-CB-01',
  type: 'brake_failure',
  severity: 'HIGH',
  deadline: '2099-01-01T08:00:00Z',
  assigneeId,
  status,
  source: 'MANUAL',
  createdAt: '2026-12-13T08:00:00Z',
  closedAt: null,
  description: null,
  reporterName: null,
})
const event = (id: number, eventType: string, extra = {}) => ({
  id,
  eventType,
  actorName: 'André Lopes',
  previousStatus: null,
  newStatus: null,
  newAssigneeId: null,
  occurredAt: `2026-12-13T${String(8 + id).padStart(2, '0')}:00:00Z`,
  faultType: null,
  faultSeverity: null,
  telemetryEventTime: null,
  ...extra,
})
const HISTORY = [
  event(1, 'CREATED', { newStatus: 'OPEN' }),
  event(2, 'ASSIGNED', { newAssigneeId: 5 }),
  event(3, 'STATUS_CHANGED', { previousStatus: 'OPEN', newStatus: 'IN_PROGRESS' }),
  event(4, 'TELEMETRY_LINKED', { actorName: null, faultType: 'brake_failure', faultSeverity: 'HIGH' }),
]

/** GET /technicians answers TECHNICIANS, GET /tickets/12 answers `details`, PATCH calls answer 200. */
function open(details: unknown) {
  const fetch = mockApi((url, init) => {
    if (url === '/api/technicians') return [200, TECHNICIANS]
    return init?.method === 'PATCH' ? [200, {}] : [200, details]
  })
  render(<TicketPage id="12" />)
  return fetch
}
const details = (status: string, assigneeId: number | null = null) => ({
  ticket: ticket(status, assigneeId),
  history: HISTORY,
  interventions: [],
})
const patches = (fetch: ReturnType<typeof mockApi>) => apiCalls(fetch).filter(([, init]) => init?.method === 'PATCH')

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('TicketPage', () => {
  it.each([
    ['OPEN', 'Start work', 'IN_PROGRESS'],
    ['IN_PROGRESS', 'Mark as resolved', 'RESOLVED'],
    ['RESOLVED', 'Close ticket', 'CLOSED'],
  ])('offers only the next step for a %s ticket', async (status, action, next) => {
    const fetch = open(details(status, 5))

    await userEvent.click(await screen.findByRole('button', { name: action }))

    expect(within(screen.getByRole('main')).getAllByRole('button').map((b) => b.textContent)).toEqual(['Reassign', action])
    expect(patches(fetch)).toEqual([['/api/tickets/12/status', expect.objectContaining({ body: JSON.stringify({ status: next }) })]])
  })

  it('offers no action on a closed ticket', async () => {
    open(details('CLOSED', 5))

    expect(await screen.findByText('This ticket is closed.')).toBeTruthy()
    expect(within(screen.getByRole('main')).queryAllByRole('button')).toHaveLength(0)
  })

  it('assigns the ticket to the chosen technician and reloads it', async () => {
    const fetch = open(details('OPEN'))
    expect(await screen.findByText('Nobody yet')).toBeTruthy()
    await screen.findByRole('option', { name: 'Pedro Santos' })

    await userEvent.selectOptions(screen.getByLabelText('Technician'), 'Pedro Santos')
    await userEvent.click(screen.getByRole('button', { name: 'Assign' }))

    expect(patches(fetch)).toEqual([['/api/tickets/12/assign', expect.objectContaining({ body: JSON.stringify({ technicianId: 5 }) })]])
    await vi.waitFor(() => expect(apiCalls(fetch).filter(([url]) => url === '/api/tickets/12')).toHaveLength(2))
  })

  it('shows the history in order with who did what', async () => {
    open(details('IN_PROGRESS', 5))

    const history = within(await screen.findByRole('region', { name: 'History' }))
    await screen.findByRole('option', { name: 'Pedro Santos' })
    expect(history.getAllByRole('listitem').map((li) => li.textContent)).toEqual([
      'Ticket opened13 Dec 2026 · 09:00 · André Lopes',
      'Assigned to Pedro Santos13 Dec 2026 · 10:00 · André Lopes',
      'Open → In progress13 Dec 2026 · 11:00 · André Lopes',
      'Telemetry fault: Brake failure (high)13 Dec 2026 · 12:00',
    ])
  })

  it('marks an automatic ticket and lists every repeated telemetry fault', async () => {
    const fault = (id: number, severity: string, time: string) =>
      event(id, 'TELEMETRY_LINKED', { actorName: null, faultType: 'brake_failure', faultSeverity: severity, telemetryEventTime: time })
    open({
      ticket: { ...ticket('OPEN'), source: 'TELEMETRY' },
      history: [
        event(1, 'CREATED', { actorName: null, newStatus: 'OPEN' }),
        fault(2, 'medium', '2026-12-13T09:58:00Z'),
        fault(3, 'medium', '2026-12-13T10:28:00Z'),
        fault(4, 'high', '2026-12-13T11:58:00Z'),
      ],
      interventions: [],
    })

    expect((await screen.findByRole('heading', { level: 2, name: /Brake failure/ })).textContent).toBe('Brake failure on MT-CB-01Automatic')
    const history = within(screen.getByRole('region', { name: 'History' }))
    expect(history.getAllByRole('listitem').map((li) => li.firstChild?.textContent)).toEqual([
      'Ticket opened',
      'Telemetry fault: Brake failure (medium), detected 13 Dec 2026 · 09:58',
      'Telemetry fault: Brake failure (medium), detected 13 Dec 2026 · 10:28',
      'Telemetry fault: Brake failure (high), detected 13 Dec 2026 · 11:58',
    ])
  })

  it('has no source tag on a manual ticket', async () => {
    open(details('OPEN'))

    expect((await screen.findByRole('heading', { level: 2, name: /Brake failure/ })).textContent).toBe('Brake failure on MT-CB-01')
  })

  it('shows why an action was refused', async () => {
    mockApi((url, init) => {
      if (url === '/api/technicians') return [200, TECHNICIANS]
      return init?.method === 'PATCH' ? [409, { message: 'Ticket must move to the next status' }] : [200, details('OPEN')]
    })
    render(<TicketPage id="12" />)

    await userEvent.click(await screen.findByRole('button', { name: 'Start work' }))

    expect((await screen.findByRole('alert')).textContent).toBe('Ticket must move to the next status')
  })

  const report = () => ({
    ...details('OPEN'),
    ticket: {
      ...ticket('OPEN'),
      type: 'other',
      source: 'FIELD_REPORT',
      description: 'Front brake loses pressure',
      reporterName: 'Paulo Reis',
    },
  })

  it('shows the field report with vehicle, reporter, description and photo', async () => {
    open(report())

    const section = within(await screen.findByRole('region', { name: 'Field report' }))
    expect(section.getByText('MT-CB-01 (vehicle #3)')).toBeTruthy()
    expect(section.getByText('Paulo Reis')).toBeTruthy()
    expect(section.getByText('Front brake loses pressure')).toBeTruthy()
    expect(section.getByRole<HTMLImageElement>('img', { name: 'Photo reported for MT-CB-01' }).src).toMatch(/\/api\/tickets\/12\/photo$/)
    expect(section.queryByText('No photo attached.')).toBeNull()
  })

  it('shows a placeholder when the report has no photo', async () => {
    open(report())

    fireEvent.error(await screen.findByRole('img', { name: 'Photo reported for MT-CB-01' }))

    expect(await screen.findByText('No photo attached.')).toBeTruthy()
    expect(screen.queryByRole('img')).toBeNull()
  })

  it('has no report section on a manual ticket', async () => {
    open(details('OPEN'))

    await screen.findByText('Nobody yet')
    expect(screen.queryByRole('region', { name: 'Field report' })).toBeNull()
  })

  it('says so when the ticket does not exist', async () => {
    mockApi(() => [404, { message: 'Ticket not found' }])
    render(<TicketPage id="12" />)

    expect((await screen.findByRole('alert')).textContent).toBe('This ticket does not exist or belongs to another municipality.')
  })
})
