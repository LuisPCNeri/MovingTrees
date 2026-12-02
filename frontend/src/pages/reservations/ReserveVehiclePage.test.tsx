// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ReserveVehiclePage } from './ReserveVehiclePage'

afterEach(cleanup)

const modeButton = (name: string) => screen.getByRole('button', { name })

describe('ReserveVehiclePage', () => {
  it('says the vehicle details are not available while there is no vehicle to show', () => {
    render(<ReserveVehiclePage id="7" />)
    expect(screen.getByRole('status').textContent).toBe('Vehicle details are not available yet.')
  })

  it('starts as an immediate reservation collected now', () => {
    render(<ReserveVehiclePage id="7" />)
    expect(modeButton('Immediate').getAttribute('aria-pressed')).toBe('true')
    expect(modeButton('Scheduled').getAttribute('aria-pressed')).toBe('false')
    expect((screen.getByLabelText(/^Collection/) as HTMLInputElement).readOnly).toBe(true)
    expect(screen.getByLabelText('Expected return')).toBeTruthy()
  })

  it('asks for a date and a start and end time when scheduled', async () => {
    render(<ReserveVehiclePage id="7" />)
    await userEvent.click(modeButton('Scheduled'))

    expect(modeButton('Scheduled').getAttribute('aria-pressed')).toBe('true')
    expect(screen.getByLabelText('Collection date')).toBeTruthy()
    expect(screen.getByLabelText('Start time')).toBeTruthy()
    expect(screen.getByLabelText('End time')).toBeTruthy()
    expect(screen.queryByLabelText('Expected return')).toBeNull()
  })
})
