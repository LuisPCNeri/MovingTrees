// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import type { Booking, ReservationRules, Vehicle } from '../../api/vehicles'
import { ReserveVehiclePage } from './ReserveVehiclePage'

const vehicle: Vehicle = {
  id: 7,
  code: 'MT-024',
  name: 'Electric cargo bike',
  type: 'Cargo bike',
  hubName: 'Parque Central · North Hub',
  batteryPercent: 86,
  rangeKm: 42,
  payloadKg: 80,
}
const rules: ReservationRules = { maxDurationMinutes: 120, depositCents: 2000, overtimeCentsPerMinute: 50, pickupWindowMinutes: 15 }
// local times, so the expected text does not depend on the machine's time zone
const booking = (from: string, to: string): Booking => ({
  startAt: new Date(`2030-11-23T${from}`).toISOString(),
  endAt: new Date(`2030-11-23T${to}`).toISOString(),
})
const booked = [booking('09:30', '11:30')]
// booked from 30 to 60 minutes from now
const bookedSoon = (): Booking => ({
  startAt: new Date(Date.now() + 30 * 60_000).toISOString(),
  endAt: new Date(Date.now() + 60 * 60_000).toISOString(),
})
const tricycle: Vehicle = {
  ...vehicle,
  id: 9,
  code: 'MT-027',
  name: 'Electric tricycle',
  type: 'Tricycle',
  batteryPercent: 68,
  rangeKm: 30,
}

// GET /vehicles/7/availability answers `bookings`; POST /reservations(/immediate) answers `reply`
const mockReserve = (bookings: Booking[] = [], reply: [number, unknown] = [201, { id: 42 }]) =>
  mockApi((_, init) => (init?.method === 'POST' ? reply : [200, { vehicleId: 7, from: '', to: '', bookedIntervals: bookings }]))
const posted = (fetch: ReturnType<typeof mockApi>) =>
  fetch.mock.calls.filter(([, init]) => init?.method === 'POST').map(([url, init]) => [url, JSON.parse(String(init?.body))])

/** Renders the page and waits for the booked periods to arrive. */
async function open(props: Partial<Parameters<typeof ReserveVehiclePage>[0]>, bookings: Booking[] = [], reply?: [number, unknown]) {
  const fetch = mockReserve(bookings, reply)
  render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} {...props} />)
  await waitFor(() => expect(fetch).toHaveBeenCalled())
  await act(() => new Promise((resolve) => setTimeout(resolve, 0)))
  return fetch
}

beforeEach(() => {
  mockReserve()
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

const modeButton = (name: string) => screen.getByRole('button', { name })
const input = (label: string | RegExp) => screen.getByLabelText(label) as HTMLInputElement
const submit = () => screen.getByRole('button', { name: /reservation/i }) as HTMLButtonElement
const option = (label: string, value: string) => [...(input(label) as unknown as HTMLSelectElement).options].find((o) => o.value === value)!
const change = (label: string | RegExp, value: string) => fireEvent.change(input(label), { target: { value } })

// sets the immediate return a number of minutes after the collection time
function returnAfter(minutes: number) {
  const later = new Date(Date.parse(input(/^Collection/).value) + minutes * 60_000)
  change('Expected return', new Date(later.getTime() - later.getTimezoneOffset() * 60_000).toISOString().slice(0, 16))
}

function schedule(start: string, end: string) {
  fireEvent.click(modeButton('Scheduled'))
  change('Collection date', '2030-11-23')
  change('Start time', start)
  change(/^End time/, end)
}

describe('ReserveVehiclePage', () => {
  it('says the vehicle details are not available while there is no vehicle to show', () => {
    render(<ReserveVehiclePage id="7" />)
    expect(screen.getByRole('status').textContent).toBe('Vehicle details are not available yet.')
  })

  it('asks for the booked periods of the next 30 days', async () => {
    const fetch = await open({})
    const url = new URL(String(fetch.mock.calls[0][0]), 'http://x')
    expect(url.pathname).toBe('/api/vehicles/7/availability')
    const days = (Date.parse(url.searchParams.get('to')!) - Date.parse(url.searchParams.get('from')!)) / 86_400_000
    expect(days).toBe(30)
  })

  it('starts as an immediate reservation collected now', () => {
    render(<ReserveVehiclePage id="7" />)
    expect(modeButton('Immediate').getAttribute('aria-pressed')).toBe('true')
    expect(modeButton('Scheduled').getAttribute('aria-pressed')).toBe('false')
    expect(input(/^Collection/).readOnly).toBe(true)
    expect(input('Expected return')).toBeTruthy()
  })

  it('asks for a date and a start and end time when scheduled', async () => {
    render(<ReserveVehiclePage id="7" />)
    await userEvent.click(modeButton('Scheduled'))

    expect(modeButton('Scheduled').getAttribute('aria-pressed')).toBe('true')
    expect(input('Collection date')).toBeTruthy()
    expect(input('Start time')).toBeTruthy()
    expect(input('End time')).toBeTruthy()
    expect(screen.queryByLabelText('Expected return')).toBeNull()
  })

  it('shows the vehicle, the rules and where to return it', () => {
    render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} />)
    expect(screen.getByRole('heading', { name: 'Electric cargo bike' })).toBeTruthy()
    expect(screen.getByRole('article').textContent).toContain('86% battery42 km80 kg')
    expect(screen.getByRole('meter', { name: 'Battery' }).getAttribute('aria-valuenow')).toBe('86')
    expect(screen.getByText('Maximum duration: 2 h')).toBeTruthy()
    expect(screen.getByText('Overtime: €0.50 per minute')).toBeTruthy()
    expect(screen.getByText('Collect within 15 minutes of the reservation start time.')).toBeTruthy()
    expect(submit().textContent).toBe('Confirm reservation')
  })

  it('blocks a period over the maximum duration before it is submitted', { meta: { requirements: ['MT-37', 'MT-50'] } }, () => {
    render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} />)
    schedule('09:45', '14:15')

    expect(screen.getByRole('alert').textContent).toContain('Requested: 4 h 30 min · 09:45–14:15')
    expect(input(/^End time/).getAttribute('aria-invalid')).toBe('true')
    expect(screen.getByText('Longer than the 2 h limit.')).toBeTruthy()
    expect(screen.getByText('Use a return time no later than 11:45.')).toBeTruthy()
    expect(submit().textContent).toBe('Reservation blocked')
    expect(submit().disabled).toBe(true)
  })

  it('moves the end back to the maximum duration on request', () => {
    render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} />)
    schedule('09:45', '14:15')
    fireEvent.click(modeButton('Use the 2 h limit'))

    expect(input(/^End time/).value).toBe('11:45')
    expect(screen.queryByRole('alert')).toBeNull()
    expect(submit().disabled).toBe(false)
  })

  it('blocks an immediate return over the maximum duration', { meta: { requirements: ['MT-37', 'MT-50'] } }, () => {
    render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} />)
    returnAfter(180)

    expect(screen.getByRole('alert').textContent).toContain('Requested: 3 h')
    expect(submit().disabled).toBe(true)
  })

  it('disables the booked slots and lists the booked periods of the day', { meta: { requirements: ['MT-37'] } }, async () => {
    await open({}, booked)
    fireEvent.click(modeButton('Scheduled'))
    change('Collection date', '2030-11-23')

    expect(screen.getByText('Already booked: 09:30–11:30')).toBeTruthy()
    expect(option('Start time', '09:15').disabled).toBe(false)
    expect(option('Start time', '09:30').disabled).toBe(true)
    expect(option('Start time', '11:15').textContent).toBe('11:15 (booked)')
    expect(option('Start time', '11:30').disabled).toBe(false)

    change('Start time', '08:30')
    expect(option('End time', '09:30').disabled).toBe(false)
    expect(option('End time', '09:45').disabled).toBe(true)
    expect(option('End time', '08:30')).toBeUndefined()
  })

  it('does not list bookings from other days', async () => {
    await open({}, booked)
    fireEvent.click(modeButton('Scheduled'))
    change('Collection date', '2030-11-24')

    expect(screen.queryByText(/Already booked/)).toBeNull()
    expect(option('Start time', '10:00').disabled).toBe(false)
  })

  it('explains why an immediate return that runs into a booking is unavailable', { meta: { requirements: ['MT-37'] } }, async () => {
    await open({}, [bookedSoon()])
    returnAfter(90)

    const alert = screen.getByRole('alert')
    expect(alert.textContent).toContain('This time is unavailable')
    expect(alert.textContent).toContain('MT-024 is already reserved from')
    expect(submit().disabled).toBe(true)
  })

  it('sends the scheduled period and opens the new reservation', { meta: { requirements: ['MT-37'] } }, async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    const fetch = await open({})
    schedule('09:45', '11:00')
    fireEvent.click(submit())

    await waitFor(() => expect(assign).toHaveBeenCalledWith('/reservations/42'))
    expect(posted(fetch)).toEqual([['/api/reservations', { vehicleId: 7, ...booking('09:45', '11:00') }]])
  })

  it('starts an immediate reservation for the chosen duration', { meta: { requirements: ['MT-37'] } }, async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    const fetch = await open({})
    returnAfter(45)
    fireEvent.click(submit())

    await waitFor(() => expect(assign).toHaveBeenCalledWith('/reservations/42'))
    expect(posted(fetch)).toEqual([['/api/reservations/immediate', { vehicleId: 7, durationMinutes: 45 }]])
  })

  it('explains a period that was booked by someone else meanwhile', async () => {
    await open({}, [], [409, { message: 'Reservation overlaps an existing reservation', fieldErrors: {} }])
    schedule('09:45', '11:00')
    fireEvent.click(submit())

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Reservation rejectedThe vehicle was reserved for part of this time in the meantime. Choose another time.',
    )
  })

  it('shows the rule the server says was broken and offers an alternative', { meta: { requirements: ['MT-37'] } }, async () => {
    await open(
      { alternative: tricycle },
      [],
      [422, { message: 'Reservation violates a municipal rule', fieldErrors: { reason: 'Tricycles are not available to your team.' } }],
    )
    expect(screen.queryByText('An alternative for you')).toBeNull()

    schedule('09:45', '11:00')
    fireEvent.click(submit())

    const alert = await screen.findByRole('alert')
    expect(alert.textContent).toBe('Reservation rejectedTricycles are not available to your team.')
    expect(screen.getByRole('link', { name: 'Reserve MT-027' }).getAttribute('href')).toBe('/vehicles/9/reserve')
  })

  it('clears the rejection once the period changes', async () => {
    await open({}, [], [422, { message: 'Reservation violates a municipal rule', fieldErrors: { reason: 'Battery too low.' } }])
    schedule('09:45', '11:00')
    fireEvent.click(submit())
    await screen.findByRole('alert')

    change(/^End time/, '10:30')
    expect(screen.queryByRole('alert')).toBeNull()
  })

  it('offers the alternative when the period runs into a booking', async () => {
    await open({ alternative: tricycle }, [bookedSoon()])
    returnAfter(15)
    expect(screen.queryByText('An alternative for you')).toBeNull()

    returnAfter(90)
    expect(screen.getByText('An alternative for you')).toBeTruthy()
  })

  it('can still send a reservation when the booked periods could not be checked', async () => {
    mockApi((_, init) => (init?.method === 'POST' ? [201, { id: 42 }] : [500, { message: 'Server error' }]))
    render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} />)

    expect(await screen.findByText(/Could not check when the vehicle is booked/)).toBeTruthy()
    schedule('09:45', '11:00')
    expect(submit().disabled).toBe(false)
  })
})
