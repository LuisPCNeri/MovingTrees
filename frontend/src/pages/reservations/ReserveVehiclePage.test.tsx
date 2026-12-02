// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReservationRules, Vehicle } from '../../api/vehicles'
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

afterEach(cleanup)

const modeButton = (name: string) => screen.getByRole('button', { name })
const input = (label: string | RegExp) => screen.getByLabelText(label) as HTMLInputElement
const submit = () => screen.getByRole('button', { name: /reservation/i }) as HTMLButtonElement
const change = (label: string | RegExp, value: string) => fireEvent.change(input(label), { target: { value } })

function schedule(start: string, end: string) {
  fireEvent.click(modeButton('Scheduled'))
  change('Collection date', '2026-11-23')
  change('Start time', start)
  change(/^End time/, end)
}

describe('ReserveVehiclePage', () => {
  it('says the vehicle details are not available while there is no vehicle to show', () => {
    render(<ReserveVehiclePage id="7" />)
    expect(screen.getByRole('status').textContent).toBe('Vehicle details are not available yet.')
    expect(submit().disabled).toBe(true)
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

  it('blocks a period over the maximum duration before it is submitted', () => {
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

  it('blocks an immediate return over the maximum duration', () => {
    render(<ReserveVehiclePage id="7" vehicle={vehicle} rules={rules} />)
    const now = Date.parse(input(/^Collection/).value)
    const later = new Date(now + 3 * 3600_000 - new Date(now).getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
    change('Expected return', later)

    expect(screen.getByRole('alert').textContent).toContain('Requested: 3 h')
    expect(submit().disabled).toBe(true)
  })
})
