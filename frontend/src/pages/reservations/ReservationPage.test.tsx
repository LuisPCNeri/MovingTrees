// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { ReservationPage } from './ReservationPage'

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
  })
})
