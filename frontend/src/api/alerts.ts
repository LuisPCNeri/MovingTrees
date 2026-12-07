import { request, type Page } from './users'

// Mirrors the GET /alerts items in docs/api.md
export interface OccupancyAlert {
  id: number
  hub: { id: number; name: string }
  /** MINIMUM = too few vehicles, MAXIMUM = too many */
  limitType: 'MINIMUM' | 'MAXIMUM'
  active: boolean
  raisedAt: string
  /** null while the alert is active */
  clearedAt: string | null
}

export const ALERT_LABELS: Record<OccupancyAlert['limitType'], string> = { MINIMUM: 'Too few vehicles', MAXIMUM: 'Too many vehicles' }

/** One page of active or resolved alerts, optionally for one hub. */
export function listAlerts(query: { active: boolean; hubId: string; page: number }, signal?: AbortSignal): Promise<Page<OccupancyAlert>> {
  const params = new URLSearchParams({ active: String(query.active), page: String(query.page), size: '20' })
  if (query.hubId) params.set('hubId', query.hubId)
  return request(`/alerts?${params}`, { signal })
}
