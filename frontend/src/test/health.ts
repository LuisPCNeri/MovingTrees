import type { TechnicalMetrics } from '../api/dashboard'

/** Technical indicators of a municipality whose service is within every threshold. */
export const HEALTHY: TechnicalMetrics = {
  windowStart: '2026-12-13T10:00:00Z',
  windowEnd: '2026-12-13T10:05:00Z',
  requestCount: 240,
  averageLatencyMs: 38.5,
  p95LatencyMs: 120,
  errorRatePercent: 0.42,
  averageTelemetryDelaySeconds: 2.1,
  errorRateThresholdPercent: 5,
  telemetryDelayThresholdSeconds: 60,
  degraded: false,
  activeAlerts: [],
}

/** The same municipality with the API error rate above its threshold. */
export const API_DEGRADED: TechnicalMetrics = {
  ...HEALTHY,
  errorRatePercent: 7.5,
  degraded: true,
  activeAlerts: [{ id: 9, component: 'API', thresholdValue: 5, observedValue: 7.5, raisedAt: '2026-12-13T10:02:00Z' }],
}
