// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { PaymentPage } from './PaymentPage'

const MOVEMENT = {
  id: 17,
  teamId: 3,
  teamName: 'Parks and Gardens',
  workerId: 8,
  workerName: 'Paulo Silva',
  vehicleId: 12,
  vehicleSerial: 'MT-EB-12',
  date: '2026-12-09T12:30:00Z',
  type: 'OVERTIME_CHARGE',
  amount: 2.5,
  testTransaction: true,
}
const LABEL = 'Test transaction, no real monetary effect.'

function open(reply: [number, unknown]) {
  const fetch = mockApi(() => reply)
  render(<PaymentPage id="17" />)
  return fetch
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('PaymentPage', () => {
  it('shows the movement with team, worker, vehicle, date, type and amount', async () => {
    const fetch = open([200, MOVEMENT])

    expect((await screen.findByRole('heading', { level: 2 })).textContent).toBe('€2.50')
    expect(fetch).toHaveBeenCalledWith('/api/payments/17', expect.anything())
    const details = [...document.querySelectorAll('dd')].map((d) => d.textContent)
    expect(details).toEqual(['9 Dec 2026 · 12:30', 'Parks and Gardens', 'Paulo Silva', 'MT-EB-12'])
    expect(screen.getByText('Overtime')).toBeTruthy()
  })

  it.each(['DEPOSIT_HOLD', 'DEPOSIT_RELEASE', 'OVERTIME_CHARGE'])(
    'always labels a %s test entry as having no real effect',
    async (type) => {
      open([200, { ...MOVEMENT, type }])

      expect(await screen.findByText(LABEL)).toBeTruthy()
    },
  )

  it('has no test label for a real entry', async () => {
    open([200, { ...MOVEMENT, testTransaction: false }])

    await screen.findByRole('heading', { level: 2 })
    expect(screen.queryByText(LABEL)).toBeNull()
  })

  it('says so when the movement is missing or from another municipality', async () => {
    open([404, { message: 'Payment not found: 17' }])

    expect((await screen.findByRole('alert')).textContent).toBe('This movement does not exist or belongs to another municipality.')
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Movement not found')
  })
})
