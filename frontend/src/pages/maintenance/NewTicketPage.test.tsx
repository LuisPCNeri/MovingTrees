// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BIKE, pageOf } from '../../test/fleet'
import { apiCalls, mockApi } from '../../test/mockApi'
import { NewTicketPage } from './NewTicketPage'

const CREATED = { id: 31, vehicleId: 1, vehicleSerial: 'MT-024', deadline: '2026-12-13T20:00:00Z', status: 'OPEN' }

/** GET /vehicles answers BIKE, POST /tickets answers `save`. */
function open(save: [number, unknown] = [201, CREATED]) {
  const fetch = mockApi((_url, init) => (init?.method === 'POST' ? save : [200, pageOf([BIKE])]))
  render(<NewTicketPage />)
  return fetch
}
const choose = async (label: string, option: string) => userEvent.selectOptions(screen.getByLabelText(new RegExp(`^${label}`)), option)
const submit = () => userEvent.click(screen.getByRole('button', { name: 'Open ticket' }))
const posts = (fetch: ReturnType<typeof mockApi>) => apiCalls(fetch).filter(([, init]) => init?.method === 'POST')

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('NewTicketPage', () => {
  it('asks for the vehicle, fault type and severity before sending', async () => {
    const fetch = open()
    await screen.findByRole('option', { name: 'MT-024 · Urban Cargo 500' })

    await submit()

    expect(screen.getByText('Choose the vehicle.')).toBeTruthy()
    expect(screen.getByText('Choose the fault type.')).toBeTruthy()
    expect(screen.getByText('Choose the severity.')).toBeTruthy()
    expect(posts(fetch)).toHaveLength(0)
  })

  it.each([
    ['Low', '72 h', '16 Dec 2026 · 12:00'],
    ['Critical', '2 h', '13 Dec 2026 · 14:00'],
  ])('previews the deadline of a %s ticket', async (severity, window, by) => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-13T12:00:00Z'))
    open()

    await choose('Severity', severity)

    expect(screen.getByRole('status').textContent).toBe(
      `${severity} tickets are due within ${window}, by about ${by}. The exact deadline is set when the ticket is saved.`,
    )
  })

  it('opens the ticket and shows the deadline the backend set', async () => {
    const fetch = open()
    await screen.findByRole('option', { name: 'MT-024 · Urban Cargo 500' })
    await choose('Vehicle', 'MT-024 · Urban Cargo 500')
    await choose('Fault type', 'Brake failure')
    await choose('Severity', 'High')

    await submit()

    expect((await screen.findByText(/Ticket #31 opened/)).textContent).toBe(
      'Ticket #31 opened for MT-024. Repair it by 13 Dec 2026 · 20:00.',
    )
    expect(posts(fetch)[0][1]?.body).toBe(JSON.stringify({ vehicleId: 1, type: 'brake_failure', severity: 'HIGH' }))
  })

  it('shows the reason the backend refuses the ticket', async () => {
    open([404, { message: 'Vehicle not found: 1' }])
    await screen.findByRole('option', { name: 'MT-024 · Urban Cargo 500' })
    await choose('Vehicle', 'MT-024 · Urban Cargo 500')
    await choose('Fault type', 'GPS failure')
    await choose('Severity', 'Low')

    await submit()

    expect((await screen.findByRole('alert')).textContent).toBe('Vehicle not found: 1')
  })
})
