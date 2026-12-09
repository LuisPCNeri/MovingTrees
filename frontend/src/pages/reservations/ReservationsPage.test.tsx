// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { pageOf } from '../../test/fleet'
import type { Reservation } from '../../api/reservations'
import { ReservationsPage } from './ReservationsPage'

const at = (h: number, m: number) => new Date(2026, 11, 9, h, m).toISOString()
const confirmed: Reservation = {
  id: 42,
  status: 'CONFIRMED',
  vehicleName: 'Electric cargo bike',
  vehicleCode: 'MT-024',
  hubName: 'Parque Central',
  startAt: at(9, 45),
  endAt: at(11, 45),
  pickupDeadline: at(10, 0),
  createdAt: at(8, 30),
}
const started: Reservation = { ...confirmed, id: 43, status: 'IN_PROGRESS', vehicleCode: 'MT-025' }
const expired: Reservation = { ...confirmed, id: 44, status: 'EXPIRED', vehicleCode: 'MT-026' }

// GET /reservations answers `list`; POST .../cancel answers `cancel`
function mockReservations(list: Reservation[], cancel: [number, unknown] = [200, { ...confirmed, status: 'CANCELLED' }]) {
  return mockApi((_url, init) => (init?.method === 'POST' ? cancel : [200, pageOf(list)]))
}
const card = async (code: string) => (await screen.findByRole('article', { name: `Electric cargo bike · ${code}` })) as HTMLElement
const posts = (fetch: ReturnType<typeof mockApi>) => fetch.mock.calls.filter(([, init]) => init?.method === 'POST').map(([url]) => url)

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('ReservationsPage', () => {
  it('lists the reservations with their status', async () => {
    const fetch = mockReservations([confirmed, started, expired])
    render(<ReservationsPage />)

    expect(within(await card('MT-024')).getByText('Confirmed')).toBeTruthy()
    expect(within(await card('MT-025')).getByText('In progress')).toBeTruthy()
    expect(within(await card('MT-026')).getByText('Reservation released because it was not collected.')).toBeTruthy()
    expect(
      within(await card('MT-024'))
        .getByRole('link', { name: 'View details' })
        .getAttribute('href'),
    ).toBe('/reservations/42')
    expect(fetch.mock.calls[0][0]).toBe('/api/reservations?page=0&size=20')
  })

  it('filters by status', async () => {
    const fetch = mockReservations([expired])
    render(<ReservationsPage />)
    await card('MT-026')

    await userEvent.selectOptions(screen.getByLabelText('Status'), 'Expired')

    expect(fetch.mock.calls.at(-1)?.[0]).toBe('/api/reservations?page=0&size=20&status=EXPIRED')
  })

  it('only offers to cancel a reservation that has not started', async () => {
    mockReservations([confirmed, started, expired])
    render(<ReservationsPage />)

    expect(within(await card('MT-024')).getByRole('button', { name: 'Cancel reservation' })).toBeTruthy()
    expect(within(await card('MT-025')).queryByRole('button', { name: 'Cancel reservation' })).toBeNull()
    expect(within(await card('MT-026')).queryByRole('button', { name: 'Cancel reservation' })).toBeNull()
  })

  it('asks for confirmation before cancelling and then shows it as cancelled', async () => {
    const fetch = mockReservations([confirmed])
    render(<ReservationsPage />)
    const article = await card('MT-024')

    await userEvent.click(within(article).getByRole('button', { name: 'Cancel reservation' }))
    expect(posts(fetch)).toEqual([])
    expect(within(article).getByRole('alertdialog').textContent).toContain('Cancel the reservation of Electric cargo bike · MT-024?')

    await userEvent.click(within(article).getByRole('button', { name: 'Yes, cancel it' }))

    expect(await within(article).findByText('This reservation was cancelled.')).toBeTruthy()
    expect(within(article).getByText('Cancelled')).toBeTruthy()
    expect(within(article).queryByRole('button', { name: 'Cancel reservation' })).toBeNull()
    expect(posts(fetch)).toEqual(['/api/reservations/42/cancel'])
  })

  it('keeps the reservation when the confirmation is dismissed', async () => {
    const fetch = mockReservations([confirmed])
    render(<ReservationsPage />)
    const article = await card('MT-024')

    await userEvent.click(within(article).getByRole('button', { name: 'Cancel reservation' }))
    await userEvent.click(within(article).getByRole('button', { name: 'Cancel' }))

    expect(within(article).queryByRole('alertdialog')).toBeNull()
    expect(within(article).getByText('Confirmed')).toBeTruthy()
    expect(posts(fetch)).toEqual([])
  })

  it('explains when the trip started before the cancel arrived', async () => {
    mockReservations([confirmed], [409, { message: 'Reservation already started' }])
    render(<ReservationsPage />)
    const article = await card('MT-024')

    await userEvent.click(within(article).getByRole('button', { name: 'Cancel reservation' }))
    await userEvent.click(within(article).getByRole('button', { name: 'Yes, cancel it' }))

    expect((await within(article).findByRole('alert')).textContent).toBe(
      'This reservation can no longer be cancelled: the trip already started or ended.',
    )
  })

  it('says when there are no reservations', async () => {
    mockReservations([])
    render(<ReservationsPage />)
    expect(await screen.findByText('You have no reservations yet.')).toBeTruthy()
  })

  it('shows the error when the list fails to load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<ReservationsPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
