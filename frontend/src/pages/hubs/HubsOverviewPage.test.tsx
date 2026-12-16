// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { dateTime } from '../../format'
import { HubsOverviewPage } from './HubsOverviewPage'

const IDS: Record<string, number> = { 'Parque Central': 1, 'Jardim Botânico': 2, 'Praça do Peixe': 3 }
const hub = (name: string, occupancy: number, minOccupancy: number | null, maxOccupancy: number | null, activeAlert: unknown = null) => ({
  id: IDS[name],
  name,
  municipality: 'Aveiro',
  occupancy,
  minOccupancy,
  maxOccupancy,
  activeAlert,
})
const RAISED = '2026-12-04T09:30:00Z'

/** The card of the hub with this name. */
const card = async (name: string) => within((await screen.findByRole('link', { name })).closest('li')!)

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('HubsOverviewPage', () => {
  it.each([
    ['below', 1, 'Below range'],
    ['within', 3, 'Within range'],
    ['within at the lower limit', 2, 'Within range'],
    ['within at the upper limit', 5, 'Within range'],
    ['above', 6, 'Above range'],
  ])('marks a count %s the range', async (_, occupancy, label) => {
    const fetch = mockApi(() => [200, [hub('Parque Central', occupancy, 2, 5)]])
    render(<HubsOverviewPage />)

    const parque = await card('Parque Central')
    expect(parque.getByText(String(occupancy)).nextElementSibling?.textContent).toBe('vehicles')
    expect(parque.getByText('Range: 2–5 vehicles')).toBeTruthy()
    expect(parque.getByText(label)).toBeTruthy()
    expect(fetch.mock.calls[0][0]).toBe('/api/hubs/overview')
  })

  it('reads a range with only one limit', async () => {
    mockApi(() => [200, [hub('Parque Central', 1, 2, null), hub('Jardim Botânico', 9, null, 8)]])
    render(<HubsOverviewPage />)

    const parque = await card('Parque Central')
    expect(parque.getByText('Range: At least 2 vehicles')).toBeTruthy()
    expect(parque.getByText('Below range')).toBeTruthy()
    const jardim = await card('Jardim Botânico')
    expect(jardim.getByText('Range: Up to 8 vehicles')).toBeTruthy()
    expect(jardim.getByText('Above range')).toBeTruthy()
  })

  it('shows no range state for a hub without limits', async () => {
    mockApi(() => [200, [hub('Parque Central', 4, null, null)]])
    render(<HubsOverviewPage />)

    const parque = await card('Parque Central')
    expect(parque.getByText('No range set')).toBeTruthy()
    expect(parque.queryByText(/range$/)).toBeNull()
  })

  it('shows the active alert of a hub and counts the hubs that need attention', async () => {
    mockApi(() => [
      200,
      [
        hub('Parque Central', 1, 2, 5, { id: 3, limitType: 'MINIMUM', raisedAt: RAISED }),
        hub('Jardim Botânico', 9, 2, 5, { id: 4, limitType: 'MAXIMUM', raisedAt: RAISED }),
        hub('Praça do Peixe', 3, 2, 5),
      ],
    ])
    render(<HubsOverviewPage />)

    expect((await card('Parque Central')).getByText(`Too few vehicles since ${dateTime(RAISED)}`)).toBeTruthy()
    expect((await card('Jardim Botânico')).getByText(`Too many vehicles since ${dateTime(RAISED)}`)).toBeTruthy()
    expect((await card('Praça do Peixe')).queryByText(/since/)).toBeNull()
    expect(screen.getByText(/2 hubs need attention\./)).toBeTruthy()
  })

  it('links each card to its hub page', async () => {
    mockApi(() => [200, [hub('Parque Central', 3, 2, 5)]])
    render(<HubsOverviewPage />)
    expect((await screen.findByRole('link', { name: 'Parque Central' })).getAttribute('href')).toBe('/hubs/1')
  })

  it('says when there are no hubs', async () => {
    mockApi(() => [200, []])
    render(<HubsOverviewPage />)
    expect(await screen.findByText('No hubs yet.')).toBeTruthy()
  })

  it('shows the error when the overview cannot load', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<HubsOverviewPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
