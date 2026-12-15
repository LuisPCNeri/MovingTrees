// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { assignedTicket } from '../../test/tickets'
import { apiCalls, mockApi } from '../../test/mockApi'
import { InterventionPage } from './InterventionPage'

const MINE = [assignedTicket('OPEN', '2099-01-01T08:00:00Z')]

function open() {
  const fetch = mockApi((url, init) => {
    if (url === '/api/technician/tickets') return [200, MINE]
    return init?.method === 'POST' ? [201, { id: 1 }] : [200, {}]
  })
  render(<InterventionPage id="7" />)
  return fetch
}
const sent = (fetch: ReturnType<typeof mockApi>) =>
  apiCalls(fetch)
    .filter(([, init]) => init?.method)
    .map(([url, init]) => [url, init?.method, init?.body && JSON.parse(String(init.body))])

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('InterventionPage', () => {
  it('offers the three intervention types', async () => {
    open()

    const radios = await screen.findAllByRole('radio')
    expect(radios.map((r) => r.closest('label')?.textContent)).toEqual(['Inspection', 'Repair', 'Battery replacement'])
    expect(radios.some((r) => (r as HTMLInputElement).checked)).toBe(false)
  })

  it('asks for a type, and for notes on a repair, before sending', async () => {
    const fetch = open()
    await userEvent.click(await screen.findByRole('button', { name: 'Record intervention' }))
    expect(screen.getByText('Choose what you did.')).toBeTruthy()

    await userEvent.click(screen.getByRole('radio', { name: 'Repair' }))
    await userEvent.click(screen.getByRole('button', { name: 'Record intervention' }))

    expect(screen.getByText('Describe the repair.')).toBeTruthy()
    expect(screen.getByLabelText(/^Notes/).getAttribute('aria-invalid')).toBe('true')
    expect(sent(fetch)).toEqual([])
  })

  it('records an inspection without notes and clears the form', async () => {
    const fetch = open()
    await userEvent.click(await screen.findByRole('radio', { name: 'Inspection' }))
    await userEvent.click(screen.getByRole('button', { name: 'Record intervention' }))

    expect(await screen.findByText('Inspection recorded.')).toBeTruthy()
    expect(sent(fetch)).toEqual([['/api/tickets/7/interventions', 'POST', { type: 'INSPECTION', notes: null }]])
    expect((screen.getByRole('radio', { name: 'Inspection' }) as HTMLInputElement).checked).toBe(false)
  })

  it('asks before closing and does nothing on cancel', async () => {
    const fetch = open()
    await userEvent.click(await screen.findByRole('button', { name: 'Close ticket' }))

    expect(screen.getByRole('alertdialog').textContent).toContain('Close ticket #7? No more work can be recorded on it.')
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(sent(fetch)).toEqual([])
  })

  it('closes an open ticket one step at a time after confirmation', async () => {
    const fetch = open()
    await userEvent.click(await screen.findByRole('button', { name: 'Close ticket' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, close ticket' }))

    expect(await screen.findByText(/Ticket #7 closed\./)).toBeTruthy()
    expect(sent(fetch)).toEqual(['IN_PROGRESS', 'RESOLVED', 'CLOSED'].map((status) => ['/api/tickets/7/status', 'PATCH', { status }]))
    expect(screen.getByRole('link', { name: 'Back to my repairs' }).getAttribute('href')).toBe('/tech/tickets')
  })
})
