// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { pageOf } from '../../test/fleet'
import { dateTime } from '../../format'
import { AlertsPage } from './AlertsPage'

const RAISED = '2026-12-04T09:30:00Z'
const CLEARED = '2026-12-04T11:00:00Z'
const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 1 },
  { id: 2, name: 'Jardim Botânico', latitude: 0, longitude: 0, greenSpace: false, occupancy: 9 },
]
const open = { id: 7, hub: { id: 1, name: 'Parque Central' }, limitType: 'MINIMUM', active: true, raisedAt: RAISED, clearedAt: null }
const closed = { ...open, id: 5, hub: { id: 2, name: 'Jardim Botânico' }, limitType: 'MAXIMUM', active: false, clearedAt: CLEARED }

// GET /hubs answers HUBS; GET /alerts answers the active or resolved page
function mockAlerts(active: unknown[] = [open], resolved: unknown[] = [closed]) {
  return mockApi((url) => {
    if (url === '/api/hubs') return [200, HUBS]
    return [200, pageOf(url.includes('active=true') ? active : resolved)]
  })
}
const alertUrls = (fetch: ReturnType<typeof mockApi>) => fetch.mock.calls.map(([url]) => url).filter((url) => url.startsWith('/api/alerts'))
const rows = async () =>
  within(await screen.findByRole('table'))
    .getAllByRole('row')
    .map((r) => r.textContent)

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('AlertsPage', () => {
  it('starts on the active alerts', async () => {
    const fetch = mockAlerts()
    render(<AlertsPage />)

    expect(screen.getByRole('tab', { name: 'Active' }).getAttribute('aria-selected')).toBe('true')
    expect(await rows()).toEqual(['HubProblemRaised', `Parque CentralToo few vehicles${dateTime(RAISED)}`])
    expect(screen.getByRole('link', { name: 'Parque Central' }).getAttribute('href')).toBe('/hubs/1')
    expect(alertUrls(fetch)).toEqual(['/api/alerts?active=true&page=0&size=20'])
  })

  it('shows the resolved alerts with when they were resolved', async () => {
    const fetch = mockAlerts()
    render(<AlertsPage />)
    await screen.findByRole('link', { name: 'Parque Central' })

    await userEvent.click(screen.getByRole('tab', { name: 'Resolved' }))
    await screen.findByRole('link', { name: 'Jardim Botânico' })

    expect(screen.getByRole('tab', { name: 'Resolved' }).getAttribute('aria-selected')).toBe('true')
    expect(await screen.findByRole('heading', { name: 'Resolved alerts' })).toBeTruthy()
    expect(await rows()).toEqual(['HubProblemRaisedResolved', `Jardim BotânicoToo many vehicles${dateTime(RAISED)}${dateTime(CLEARED)}`])
    expect(alertUrls(fetch)).toContain('/api/alerts?active=false&page=0&size=20')
  })

  it.each([
    ['Active', 'No active alerts. Every hub is within its range.'],
    ['Resolved', 'No resolved alerts yet.'],
  ])('says when the %s tab is empty', async (tab, message) => {
    mockAlerts([], [])
    render(<AlertsPage />)
    await userEvent.click(screen.getByRole('tab', { name: tab }))
    expect(await screen.findByText(message)).toBeTruthy()
  })

  it('filters by hub, back on the first page', async () => {
    const fetch = mockApi((url) => {
      if (url === '/api/hubs') return [200, HUBS]
      return [200, pageOf([open], { page: url.includes('page=1') ? 1 : 0, totalElements: 21, totalPages: 2 })]
    })
    render(<AlertsPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Next page' }))
    await screen.findByText('Showing 21–21 of 21')
    await screen.findByRole('option', { name: 'Jardim Botânico' })

    fireEvent.change(screen.getByLabelText('Hub'), { target: { value: '2' } })

    await vi.waitFor(() => expect(alertUrls(fetch)).toContain('/api/alerts?active=true&page=0&size=20&hubId=2'))
  })

  it('keeps the hub filter when switching tabs', async () => {
    const fetch = mockAlerts()
    render(<AlertsPage />)
    await screen.findByRole('option', { name: 'Jardim Botânico' })
    fireEvent.change(screen.getByLabelText('Hub'), { target: { value: '2' } })
    await userEvent.click(screen.getByRole('tab', { name: 'Resolved' }))

    await vi.waitFor(() => expect(alertUrls(fetch)).toContain('/api/alerts?active=false&page=0&size=20&hubId=2'))
  })

  it('shows the error when the alerts cannot load', async () => {
    mockApi((url) => (url === '/api/hubs' ? [200, HUBS] : [500, { message: 'Server error' }]))
    render(<AlertsPage />)
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })
})
