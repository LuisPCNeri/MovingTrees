// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { PaymentConfigPage } from './PaymentConfigPage'

const URL = '/api/municipalities/me/payment-config'
const CONFIG = { depositAmount: 10, overtimeRatePerMinute: 0.5 }

/** GET answers CONFIG, PUT answers `save`. */
function open(save: [number, unknown] = [200, { depositAmount: 12.5, overtimeRatePerMinute: 0.75 }]) {
  const fetch = mockApi((_url, init) => (init?.method === 'PUT' ? save : [200, CONFIG]))
  render(<PaymentConfigPage />)
  return fetch
}
const deposit = async () => (await screen.findByLabelText(/^Deposit/)) as HTMLInputElement
const rate = () => screen.getByLabelText(/^Overtime rate/) as HTMLInputElement
async function enter(depositValue: string, rateValue: string) {
  await userEvent.clear(await deposit())
  if (depositValue) await userEvent.type(await deposit(), depositValue)
  await userEvent.clear(rate())
  if (rateValue) await userEvent.type(rate(), rateValue)
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
}
const puts = (fetch: ReturnType<typeof mockApi>) => apiCalls(fetch).filter(([, init]) => init?.method === 'PUT')

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('PaymentConfigPage', () => {
  it('shows the current deposit and overtime rate', async () => {
    open()

    expect((await deposit()).value).toBe('10')
    expect(rate().value).toBe('0.5')
  })

  it('saves the new values and confirms it', async () => {
    const fetch = open()

    await enter('12.50', '0.75')

    expect((await screen.findByRole('status')).textContent).toBe('Saved. Reservations made from now on use these values.')
    expect(fetch).toHaveBeenCalledWith(
      URL,
      expect.objectContaining({ method: 'PUT', body: JSON.stringify({ depositAmount: 12.5, overtimeRatePerMinute: 0.75 }) }),
    )
    expect((await deposit()).value).toBe('12.50')
  })

  it.each([
    ['an empty deposit', '', '0.5'],
    ['a negative rate', '10', '-1'],
    ['more than two decimals', '10.505', '0.5'],
  ])('does not save %s', async (_case, depositValue, rateValue) => {
    const fetch = open()

    await enter(depositValue, rateValue)

    expect(screen.getByText('Enter an amount of 0 or more, with up to two decimals.')).toBeTruthy()
    expect(puts(fetch)).toHaveLength(0)
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('shows the backend errors next to the fields', async () => {
    open([400, { message: 'Validation failed', fieldErrors: { depositAmount: 'must be greater than or equal to 0.00' } }])

    await enter('1', '0')

    expect((await screen.findByRole('alert')).textContent).toBe('Validation failed')
    expect(screen.getByText('must be greater than or equal to 0.00')).toBeTruthy()
  })
})
