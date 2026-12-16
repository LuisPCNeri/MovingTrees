// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { pageOf } from '../../test/fleet'
import type { Reservation, ReservationStatus } from '../../api/reservations'
import { dateTime } from '../../format'
import { ReservationPage } from './ReservationPage'

// local times, so the expected text does not depend on the machine's time zone
const at = (h: number, m: number, s = 0) => new Date(2026, 10, 22, h, m, s).toISOString()

const reservation: Reservation = {
  id: 42,
  status: 'CONFIRMED',
  vehicleName: 'Electric cargo bike',
  vehicleCode: 'MT-024',
  hubName: 'Parque Central · North Hub',
  startAt: at(9, 45),
  endAt: at(11, 45),
  pickupDeadline: at(10, 0),
  createdAt: at(8, 30),
}
const change = (id: number, status: ReservationStatus, occurredAt: string) => ({ id, status, occurredAt })

// GET /reservations/42 answers `found`; GET .../history answers the changes
function mockReservation(found: Reservation = reservation, history: ReturnType<typeof change>[] = [change(1, 'CONFIRMED', at(8, 30))]) {
  return mockApi((url) => (url.includes('/history') ? [200, pageOf(history)] : [200, found]))
}
const historyItems = async () =>
  within(await screen.findByRole('region', { name: 'History' }))
    .findAllByRole('listitem')
    .then((items) => items.map((i) => i.textContent))

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('ReservationPage', () => {
  it('opens in the field worker area with My reservations selected', async () => {
    const fetch = mockReservation()
    render(<ReservationPage id="42" />)
    expect(screen.getByText('Field agent').tagName).toBe('P')
    expect(screen.getByText('My reservations', { selector: '[aria-current="page"]' })).toBeTruthy()
    expect(
      within(screen.getByRole('navigation', { name: 'Breadcrumb' }))
        .getByRole('link', { name: 'My reservations' })
        .getAttribute('href'),
    ).toBe('/reservations')
    await screen.findByRole('article')
    expect(fetch.mock.calls[0][0]).toBe('/api/reservations/42')
  })

  it.each([
    ['CONFIRMED', 'Confirmed'],
    ['IN_PROGRESS', 'In progress'],
    ['COMPLETED', 'Completed'],
    ['CANCELLED', 'Cancelled'],
    ['EXPIRED', 'Expired'],
  ] as const)('shows the %s status badge', async (status, label) => {
    mockReservation({ ...reservation, status })
    render(<ReservationPage id="42" />)
    expect((await screen.findByRole('article')).textContent).toContain(label)
  })

  it('shows the vehicle, slot, hub and timestamps', async () => {
    mockReservation()
    render(<ReservationPage id="42" />)
    const card = await screen.findByRole('article')
    expect(screen.getByRole('heading', { name: 'Electric cargo bike · MT-024' })).toBeTruthy()
    expect(card.textContent).toContain('22 Nov 2026 · 09:45 – 11:45')
    expect(card.textContent).toContain('Parque Central · North Hub')
    expect(card.textContent).toContain('Reserved on22 Nov 2026 · 08:30')
    expect(card.textContent).toContain('Pickup deadline22 Nov 2026 · 10:00')
  })

  it('counts down to the pickup deadline', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] })
    vi.setSystemTime(new Date(at(9, 48, 30)))
    mockReservation()
    render(<ReservationPage id="42" />)
    expect(await screen.findByText('Collect by 10:00 to keep this reservation.')).toBeTruthy()
    //let the countdown's interval effect register before advancing the fake timers
    await act(async () => {})
    expect(screen.getByRole('timer').textContent).toBe('11:30 left')

    act(() => vi.advanceTimersByTime(5000))
    expect(screen.getByRole('timer').textContent).toBe('11:25 left')

    act(() => vi.advanceTimersByTime(11 * 60 * 1000 + 25_000))
    expect(screen.getByRole('timer').textContent).toBe('Pickup time is over')
  })

  it('shows hours when the deadline is more than an hour away', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] })
    vi.setSystemTime(new Date(at(8, 30)))
    mockReservation()
    render(<ReservationPage id="42" />)
    expect((await screen.findByRole('timer')).textContent).toBe('1:30:00 left')
  })

  it('has no countdown once the reservation expired', async () => {
    mockReservation({ ...reservation, status: 'EXPIRED' })
    render(<ReservationPage id="42" />)
    expect(await screen.findByText('Reservation released because it was not collected.')).toBeTruthy()
    expect(screen.queryByRole('timer')).toBeNull()
  })

  it('says when the reservation does not exist or belongs to someone else', async () => {
    mockApi(() => [404, { message: 'Reservation not found' }])
    render(<ReservationPage id="99" />)
    expect((await screen.findByRole('alert')).textContent).toBe('This reservation does not exist or is not yours.')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Reservation not found')
    expect(screen.queryByRole('region', { name: 'History' })).toBeNull()
  })

  describe('history', () => {
    it('shows a cancelled reservation from booking to cancellation', async () => {
      const fetch = mockReservation({ ...reservation, status: 'CANCELLED' }, [
        change(1, 'CONFIRMED', at(8, 30)),
        change(2, 'CANCELLED', at(9, 10)),
      ])
      render(<ReservationPage id="42" />)

      expect(await historyItems()).toEqual([`Confirmed${dateTime(at(8, 30))}`, `Cancelled${dateTime(at(9, 10))}`])
      expect(fetch.mock.calls.map(([url]) => url)).toContain('/api/reservations/42/history?page=0&size=20')
    })

    it('shows an expired reservation released at the pickup deadline', async () => {
      mockReservation({ ...reservation, status: 'EXPIRED' }, [change(1, 'CONFIRMED', at(8, 30)), change(2, 'EXPIRED', at(10, 0))])
      render(<ReservationPage id="42" />)

      expect(await historyItems()).toEqual([`Confirmed${dateTime(at(8, 30))}`, `Expired${dateTime(at(10, 0))}`])
    })

    it('shows a completed trip with every step', async () => {
      mockReservation({ ...reservation, status: 'COMPLETED' }, [
        change(1, 'CONFIRMED', at(8, 30)),
        change(2, 'IN_PROGRESS', at(9, 50)),
        change(3, 'COMPLETED', at(11, 40)),
      ])
      render(<ReservationPage id="42" />)

      expect(await historyItems()).toEqual([
        `Confirmed${dateTime(at(8, 30))}`,
        `In progress${dateTime(at(9, 50))}`,
        `Completed${dateTime(at(11, 40))}`,
      ])
    })

    it('pages through a long history', async () => {
      const fetch = mockApi((url) =>
        url.includes('/history')
          ? [200, pageOf([change(1, 'CONFIRMED', at(8, 30))], { page: url.includes('page=1') ? 1 : 0, totalElements: 21, totalPages: 2 })]
          : [200, reservation],
      )
      render(<ReservationPage id="42" />)

      await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))

      expect(await screen.findByText('Showing 21–21 of 21')).toBeTruthy()
      expect(fetch.mock.calls.at(-1)?.[0]).toBe('/api/reservations/42/history?page=1&size=20')
    })

    it('shows the error when the history fails to load', async () => {
      mockApi((url) => (url.includes('/history') ? [500, { message: 'Server error' }] : [200, reservation]))
      render(<ReservationPage id="42" />)
      expect((await within(await screen.findByRole('region', { name: 'History' })).findByRole('alert')).textContent).toBe('Server error')
    })
  })

  describe('start trip', () => {
    const openAt = async (h: number, m: number, trip: [number, unknown] = [201, { id: 9 }]) => {
      vi.useFakeTimers({ toFake: ['Date', 'setInterval', 'clearInterval'] })
      vi.setSystemTime(new Date(at(h, m)))
      const fetch = mockApi((url) => (url === '/api/trips' ? trip : url.includes('/history') ? [200, pageOf([])] : [200, reservation]))
      render(<ReservationPage id="42" />)
      return { fetch, button: (await screen.findByRole('button', { name: 'Start trip' })) as HTMLButtonElement }
    }

    it('waits for the start time', async () => {
      const { button } = await openAt(9, 30)
      expect(button.disabled).toBe(true)
      expect(screen.getByText('You can start the trip from 09:45.')).toBeTruthy()
    })

    it('can start between the start time and the pickup deadline', async () => {
      const { button } = await openAt(9, 50)
      expect(button.disabled).toBe(false)
      expect(screen.queryByText(/You can start the trip from/)).toBeNull()
    })

    it('can no longer start once the pickup time is over', async () => {
      const { button } = await openAt(10, 5)
      expect(button.disabled).toBe(true)
    })

    it('starts the trip and shows the reservation in progress', async () => {
      const { fetch, button } = await openAt(9, 50)
      await userEvent.click(button)

      expect(await screen.findByText('The vehicle was collected and the trip is under way.')).toBeTruthy()
      expect(screen.getByRole('article').textContent).toContain('In progress')
      expect(screen.queryByRole('button', { name: 'Start trip' })).toBeNull()
      const post = fetch.mock.calls.find(([url]) => url === '/api/trips')!
      expect(JSON.parse(String(post[1]?.body))).toEqual({ reservationId: 42 })
    })

    it('shows why the backend would not start the trip', async () => {
      const { button } = await openAt(9, 50, [409, { message: 'Vehicle is not reserved for this trip', fieldErrors: {} }])
      await userEvent.click(button)

      expect((await screen.findByRole('alert')).textContent).toBe('Trip not started: Vehicle is not reserved for this trip')
      expect(button.disabled).toBe(false)
    })
  })
})
