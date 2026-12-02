// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { RecommendPage } from './RecommendPage'

afterEach(cleanup)

const input = (label: RegExp) => screen.getByLabelText(label) as HTMLInputElement
const find = () => userEvent.click(screen.getByRole('button', { name: 'Find the best vehicle' }))

describe('RecommendPage', () => {
  it('opens in the field worker area with Recommendations selected', () => {
    render(<RecommendPage />)
    expect(screen.getByText('Recommendations', { selector: '[aria-current="page"]' })).toBeTruthy()
  })

  it('asks for the load and the distance before searching', async () => {
    render(<RecommendPage />)
    await find()

    expect(screen.getByText('Enter the load in kg, more than 0.')).toBeTruthy()
    expect(screen.getByText('Enter the total distance in km, more than 0.')).toBeTruthy()
    expect(input(/^Estimated load/).getAttribute('aria-invalid')).toBe('true')
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('rejects a load or distance of zero', async () => {
    render(<RecommendPage />)
    await userEvent.type(input(/^Estimated load/), '0')
    await userEvent.type(input(/^Total distance/), '18')
    await find()

    expect(screen.getByText('Enter the load in kg, more than 0.')).toBeTruthy()
    expect(screen.queryByText(/total distance in km/)).toBeNull()
  })

  it('accepts valid requirements', async () => {
    render(<RecommendPage />)
    await userEvent.type(input(/^Estimated load/), '40')
    await userEvent.type(input(/^Total distance/), '18')
    await find()

    expect(input(/^Estimated load/).getAttribute('aria-invalid')).toBe('false')
    expect(screen.getByRole('status').textContent).toBe('Recommendations are not available yet.')
  })
})
