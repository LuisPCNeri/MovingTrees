// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { assignedTicket } from '../../test/tickets'
import { mockApi } from '../../test/mockApi'
import { TechTicketPage } from './TechTicketPage'

const MINE = [assignedTicket('IN_PROGRESS', '2026-12-13T18:00:00Z')]
const intervention = (id: number, type: string, notes: string | null, performedAt: string) => ({
  id,
  ticketId: 7,
  vehicleId: 3,
  type,
  notes,
  performedById: 5,
  performedByName: 'Pedro Santos',
  performedAt,
})

function open(interventions: unknown[], id = '7') {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-13T12:00:00Z'))
  mockApi((url) => (url === '/api/technician/tickets' ? [200, MINE] : [200, interventions]))
  render(<TechTicketPage id={id} />)
}

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('TechTicketPage', () => {
  it('stacks the fault, photo and interventions in one column for the phone', async () => {
    open([])

    const fault = await screen.findByRole('article', { name: 'Brake failure' })
    expect(fault.textContent).toBe(
      'High · In progressBrake failureVehicleMT-CB-01HubParque CentralRepair by 13 Dec 2026 · 18:00Due soonRecord work or close',
    )
    const blocks = [fault, screen.getByRole('region', { name: 'Photo' }), screen.getByRole('region', { name: 'Interventions' })]
    expect(blocks.every((b, i) => i === 0 || b.compareDocumentPosition(blocks[i - 1]) & Node.DOCUMENT_POSITION_PRECEDING)).toBe(true)
    expect(screen.getByRole('link', { name: '← My repairs' }).getAttribute('href')).toBe('/tech/tickets')
    expect(screen.getByRole('link', { name: 'Record work or close' }).getAttribute('href')).toBe('/tech/tickets/7/intervention')
  })

  it('lists the interventions in order', async () => {
    open([intervention(1, 'INSPECTION', 'Pads worn out', '2026-12-13T09:00:00Z'), intervention(2, 'REPAIR', null, '2026-12-13T10:30:00Z')])

    const list = within(await screen.findByRole('region', { name: 'Interventions' }))
    expect(list.getAllByRole('listitem').map((li) => li.textContent)).toEqual([
      'Inspection: Pads worn out13 Dec 2026 · 09:00 · Pedro Santos',
      'Repair13 Dec 2026 · 10:30 · Pedro Santos',
    ])
  })

  it('says when no work was recorded yet', async () => {
    open([])

    expect(await screen.findByText('No interventions recorded yet.')).toBeTruthy()
  })

  it('shows the photo, or a placeholder when there is none', async () => {
    open([])

    const photo = await screen.findByRole<HTMLImageElement>('img', { name: 'Photo reported for MT-CB-01' })
    expect(photo.src).toMatch(/\/api\/tickets\/7\/photo$/)
    fireEvent.error(photo)
    expect(await screen.findByText('No photo attached.')).toBeTruthy()
  })

  it('says so when the ticket is no longer in the technician list', async () => {
    open([], '9')

    expect((await screen.findByRole('alert')).textContent).toBe('This ticket is closed or no longer assigned to you.')
  })
})
