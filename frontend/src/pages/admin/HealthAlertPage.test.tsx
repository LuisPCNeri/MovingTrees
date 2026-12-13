// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { API_ALERT } from '../../test/health'
import { HealthAlertPage } from './HealthAlertPage'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

const details = () => screen.getByRole('article')

describe('HealthAlertPage', () => {
  it('shows the affected component and its values', async () => {
    const fetch = mockApi(() => [200, API_ALERT])
    render(<HealthAlertPage id="9" />)
    expect(await screen.findByRole('heading', { name: 'API' })).toBeTruthy()
    expect(fetch.mock.calls[0][0]).toBe('/api/dashboard/alerts/9')
    expect(details().textContent).toContain('Degraded')
    expect(details().textContent).toContain('Observed7.5%')
    expect(details().textContent).toContain('Threshold5%')
    expect(details().textContent).toContain('RecoveredNot yet')
  })

  it('lists the recent server errors', async () => {
    mockApi(() => [200, API_ALERT])
    render(<HealthAlertPage id="9" />)
    const rows = within(await screen.findByRole('table'))
      .getAllByRole('row')
      .slice(1)
    expect(
      rows.map((r) =>
        within(r)
          .getAllByRole('cell')
          .slice(1)
          .map((c) => c.textContent),
      ),
    ).toEqual([
      ['GET /hubs/overview', '503', '1200 ms'],
      ['POST /reservations', '500', '85 ms'],
    ])
  })

  it('says so when there are no recent errors', async () => {
    mockApi(() => [
      200,
      {
        ...API_ALERT,
        component: 'TELEMETRY',
        status: 'RECOVERED',
        observedValue: 75,
        thresholdValue: 60,
        recoveredAt: '2026-12-13T10:10:00Z',
        recentErrors: [],
      },
    ])
    render(<HealthAlertPage id="9" />)
    expect(await screen.findByText('No recent server errors.')).toBeTruthy()
    expect(screen.queryByRole('table')).toBeNull()
    expect(screen.getByRole('heading', { name: 'Telemetry reception' })).toBeTruthy()
    expect(details().textContent).toContain('Recovered')
    expect(details().textContent).toContain('Observed75 s')
    expect(details().textContent).not.toContain('Not yet')
  })

  it('says the alert does not exist when it belongs to another municipality', async () => {
    mockApi(() => [404, { message: 'Alert not found' }])
    render(<HealthAlertPage id="42" />)
    expect(await screen.findByRole('heading', { name: 'Alert not found' })).toBeTruthy()
  })

  it('shows other errors', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<HealthAlertPage id="9" />)
    expect(await screen.findByText('Server error')).toBeTruthy()
  })
})
