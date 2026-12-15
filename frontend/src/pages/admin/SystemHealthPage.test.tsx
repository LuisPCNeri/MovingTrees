// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { mockApi } from '../../test/mockApi'
import { API_DEGRADED, HEALTHY as healthy } from '../../test/health'
import type { TechnicalMetrics } from '../../api/dashboard'
import { SystemHealthPage } from './SystemHealthPage'

const degraded: TechnicalMetrics = {
  ...API_DEGRADED,
  averageTelemetryDelaySeconds: 75,
  activeAlerts: [
    ...API_DEGRADED.activeAlerts,
    { id: 8, component: 'TELEMETRY', thresholdValue: 60, observedValue: 75, raisedAt: '2026-12-13T10:01:00Z' },
  ],
}
const card = (label: string) => screen.getByText(label).parentElement!

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('SystemHealthPage', () => {
  it('shows the technical indicators against their thresholds', async () => {
    mockApi(() => [200, healthy])
    render(<SystemHealthPage />)
    await screen.findByText('All services are healthy.')
    expect(card('API requests').textContent).toContain('240')
    expect(card('Average latency').textContent).toContain('38.5 ms')
    expect(card('P95 latency').textContent).toContain('120 ms')
    expect(card('Error rate').textContent).toBe('Error rate0.42%Degraded at 5% or higher')
    expect(card('Telemetry delay').textContent).toBe('Telemetry delay2.1 sDegraded at 60 s or higher')
    expect(screen.getByText('No active alerts.')).toBeTruthy()
  })

  it('warns that the service is degraded and lists the active alerts', async () => {
    mockApi(() => [200, degraded])
    render(<SystemHealthPage />)
    expect(await screen.findByText('Service degraded: API and Telemetry reception above threshold.')).toBeTruthy()
    expect(screen.queryByText('All services are healthy.')).toBeNull()
    const alerts = within(screen.getByRole('region', { name: 'Active alerts' })).getAllByRole('listitem')
    expect(alerts).toHaveLength(2)
    expect(alerts[0].textContent).toContain('7.5% observed · threshold 5%')
    expect(alerts[1].textContent).toContain('75 s observed · threshold 60 s')
    expect(within(alerts[0]).getByRole('link', { name: 'API' }).getAttribute('href')).toBe('/admin/system-health/alerts/9')
  })

  it('shows a dash when nothing was measured in the window', async () => {
    mockApi(() => [
      200,
      {
        ...healthy,
        requestCount: 0,
        averageLatencyMs: null,
        p95LatencyMs: null,
        errorRatePercent: null,
        averageTelemetryDelaySeconds: null,
      },
    ])
    render(<SystemHealthPage />)
    await screen.findByText('All services are healthy.')
    expect(card('API requests').textContent).toContain('0')
    for (const label of ['Average latency', 'P95 latency', 'Error rate', 'Telemetry delay']) expect(card(label).textContent).toContain('—')
  })

  it('shows the error when the indicators cannot load', async () => {
    mockApi(() => [403, { message: 'Access denied' }])
    render(<SystemHealthPage />)
    expect(await screen.findByText('Access denied')).toBeTruthy()
  })
})
