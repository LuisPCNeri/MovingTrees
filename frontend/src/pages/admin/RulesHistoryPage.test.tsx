// @vitest-environment jsdom
// mockApi answers GET /teams with Pruning · Central (3) and Cleaning · Botânico (4)
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { rulesVersion } from '../../test/rules'
import { RulesHistoryPage } from './RulesHistoryPage'

const TYPES = [{ id: 12, name: 'Cargo Tricycle', batteryCapacity: 900, maxLoad: 150, autonomy: 35, municipalityId: 1 }]
const version = (n: number, effectiveAt: string, extra = {}) =>
  rulesVersion(n, effectiveAt, { restrictedVehicleTypes: [{ teamId: 4, vehicleTypeIds: [12] }], ...extra })
// newest first, like the backend
const HISTORY = [
  version(2, '2026-12-13T12:00:00Z', {
    maxTripDurationMinutes: 120,
    depositAmount: 15,
    restrictedVehicleTypes: [{ teamId: 3, vehicleTypeIds: [12] }],
  }),
  version(1, '2026-12-01T09:00:00Z'),
]

function open(history: unknown[]) {
  mockApi((url) => (url === '/api/vehicle-types' ? [200, TYPES] : [200, history]))
  render(<RulesHistoryPage />)
}
const card = async (n: number) => within(await screen.findByRole('listitem', { name: new RegExp(`^Version ${n}`) }))
const highlighted = (c: Awaited<ReturnType<typeof card>>) =>
  c.getAllByText((_, el) => !!el?.className.includes('bg-amber-50')).map((el) => el.textContent)

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('RulesHistoryPage', () => {
  it('highlights what changed from the version before, with the old value', async () => {
    open(HISTORY)

    const latest = await card(2)
    expect(latest.getByRole('heading', { level: 2 }).textContent).toBe('Version 2In force')
    expect(latest.getByText('From 13 Dec 2026 · 12:00 · 4 changes')).toBeTruthy()
    await latest.findByText('Cargo Tricycle for Pruning · Central')
    expect(highlighted(latest)).toEqual([
      'Maximum trip duration120 minwas 240 min',
      'Deposit€15.00was €10.00',
      'Cargo Tricycle for Pruning · Centraladded',
      'Cargo Tricycle for Cleaning · Botânicoremoved',
    ])
  })

  it('highlights nothing on the first version', async () => {
    open(HISTORY)

    const first = await card(1)
    expect(first.getByText('From 1 Dec 2026 · 09:00 · first version')).toBeTruthy()
    expect(first.queryAllByText((_, el) => !!el?.className.includes('bg-amber-50'))).toEqual([])
    expect(first.getAllByText('No limit')).toHaveLength(2)
  })

  it('says when no version was saved yet', async () => {
    open([])

    expect(await screen.findByText('No rules have been saved for your municipality yet.')).toBeTruthy()
    expect(screen.queryByRole('list', { name: 'Rules versions' })).toBeNull()
  })
})
