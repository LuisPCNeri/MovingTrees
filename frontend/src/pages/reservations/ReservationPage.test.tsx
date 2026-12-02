// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import type { Reservation } from '../../api/reservations'
import { ReservationPage } from './ReservationPage'

// local times, so the expected text does not depend on the machine's time zone
const at = (h: number, m: number) => new Date(2026, 10, 22, h, m).toISOString()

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

afterEach(cleanup)

describe('ReservationPage', () => {
  it('opens in the field worker area with My reservations selected', () => {
    render(<ReservationPage id="42" />)
    expect(screen.getByText('Field worker').tagName).toBe('P')
    expect(screen.getByText('My reservations', { selector: '[aria-current="page"]' })).toBeTruthy()
  })

  it('says the details are not available while there is no reservation to show', () => {
    render(<ReservationPage id="42" />)
    expect(screen.getByRole('status').textContent).toBe('Reservation details are not available yet.')
    expect(screen.queryByRole('article')).toBeNull()
  })

  it.each([
    ['CONFIRMED', 'Confirmed'],
    ['IN_PROGRESS', 'In progress'],
    ['COMPLETED', 'Completed'],
    ['CANCELLED', 'Cancelled'],
    ['EXPIRED', 'Expired'],
  ] as const)('shows the %s status badge', (status, label) => {
    render(<ReservationPage id="42" reservation={{ ...reservation, status }} />)
    expect(screen.getByRole('article').textContent).toContain(label)
  })

  it('shows the vehicle, slot, hub and timestamps', () => {
    render(<ReservationPage id="42" reservation={reservation} />)
    const card = screen.getByRole('article')
    expect(screen.getByRole('heading', { name: 'Electric cargo bike · MT-024' })).toBeTruthy()
    expect(card.textContent).toContain('22 Nov 2026 · 09:45 – 11:45')
    expect(card.textContent).toContain('Parque Central · North Hub')
    expect(card.textContent).toContain('Reserved on22 Nov 2026 · 08:30')
    expect(card.textContent).toContain('Pickup deadline22 Nov 2026 · 10:00')
  })

  it('tells the worker when to collect a confirmed reservation', () => {
    render(<ReservationPage id="42" reservation={reservation} />)
    expect(screen.getByText('Collect by 10:00 to keep this reservation.')).toBeTruthy()
  })

  it('explains why an expired reservation was released', () => {
    render(<ReservationPage id="42" reservation={{ ...reservation, status: 'EXPIRED' }} />)
    expect(screen.getByText('Reservation released because it was not collected.')).toBeTruthy()
  })
})
