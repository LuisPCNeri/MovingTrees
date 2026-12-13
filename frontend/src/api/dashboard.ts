import { request } from './users'

// Mirrors DashboardKpisResponse (docs/api.md, "Municipal dashboard")
export interface Kpis {
  utilizationPercent: number
  /** null when there is no fleet to measure */
  availabilityPercent: number | null
  availabilityTargetPercent: number
  availabilityTargetMet: boolean | null
  /** grouped by the UTC day each trip started */
  tripsPerDay: { day: string; tripCount: number }[]
  from: string
  to: string
}

export interface RepairTime {
  /** decimal hours; null when no ticket closed in the period */
  averageRepairTimeHours: number | null
  closedTicketCount: number
}

export interface HubCount {
  hubId: number
  hubName: string
  vehicleCount: number
}

/** `from`/`to` go together (half-open period); both empty means the whole history. */
export interface DashboardQuery {
  from: string
  to: string
  hubId: string
}

const params = (q: Partial<DashboardQuery>) => new URLSearchParams(Object.entries(q).filter(([, v]) => v)).toString()

export function getKpis(q: DashboardQuery, signal?: AbortSignal): Promise<Kpis> {
  return request(`/dashboard/kpis?${params(q)}`, { signal })
}

export function getRepairTime(q: DashboardQuery, signal?: AbortSignal): Promise<RepairTime> {
  return request(`/dashboard/repair-time?${params(q)}`, { signal })
}

/** Current vehicles per hub; without a hub it lists every hub of the municipality. */
export function getHubDistribution(hubId: string, signal?: AbortSignal): Promise<HubCount[]> {
  return request(`/dashboard/hub-distribution?${params({ hubId })}`, { signal })
}

export interface HealthAlert {
  id: number
  component: 'API' | 'TELEMETRY'
  thresholdValue: number
  observedValue: number
  raisedAt: string
}

export interface TechnicalMetrics {
  windowStart: string
  windowEnd: string
  requestCount: number
  averageLatencyMs: number | null
  p95LatencyMs: number | null
  errorRatePercent: number | null
  averageTelemetryDelaySeconds: number | null
  errorRateThresholdPercent: number
  telemetryDelayThresholdSeconds: number
  degraded: boolean
  activeAlerts: HealthAlert[]
}

export function getTechnicalMetrics(signal?: AbortSignal): Promise<TechnicalMetrics> {
  return request('/dashboard/technical', { signal })
}

export const COMPONENT_LABELS: Record<HealthAlert['component'], string> = { API: 'API', TELEMETRY: 'Telemetry reception' }
/** API alerts measure the 5xx error rate, telemetry alerts the reception delay. */
export const COMPONENT_UNITS: Record<HealthAlert['component'], string> = { API: '%', TELEMETRY: ' s' }

export interface RecentApiError {
  occurredAt: string
  httpMethod: string
  requestPath: string
  statusCode: number
  latencyMs: number
}

export interface HealthAlertDetails extends Omit<HealthAlert, 'raisedAt'> {
  status: 'DEGRADED' | 'RECOVERED'
  raisedAt: string
  lastCheckedAt: string
  recoveredAt: string | null
  recentErrors: RecentApiError[]
}

export const alertPath = (id: number | string) => `/admin/system-health/alerts/${id}`

export function getHealthAlert(id: string, signal?: AbortSignal): Promise<HealthAlertDetails> {
  return request(`/dashboard/alerts/${id}`, { signal })
}
