import { request, type Page } from './users'

export type TelemetryType = 'HEARTBEAT' | 'BATTERY' | 'GPS' | 'LOCK' | 'FAULT'

export const TELEMETRY_LABELS: Record<TelemetryType, string> = {
  BATTERY: 'Battery',
  GPS: 'Position',
  LOCK: 'Lock',
  FAULT: 'Fault',
  HEARTBEAT: 'Heartbeat',
}

// Mirrors TelemetryHistoryItem: one event, or (for ranges over an hour) one time bucket of events of a type
export interface TelemetryItem {
  id: number | null
  type: TelemetryType
  eventTime: string | null
  /** the event's `data` from the telemetry schema, e.g. { battery_level: 64 }; for a bucket, its latest event's */
  payload: Record<string, unknown> | null
  bucketStart: string | null
  eventCount: number | null
  averageBatteryLevel: number | null
  minimumBatteryLevel: number | null
  maximumBatteryLevel: number | null
}

/** GET /vehicles/{id}/telemetry: newest first; the backend groups the events when the range is over an hour. */
export async function listTelemetry(
  id: number,
  query: { from: Date; to: Date; page: number },
  signal?: AbortSignal,
): Promise<Page<TelemetryItem>> {
  const params = new URLSearchParams({ from: query.from.toISOString(), to: query.to.toISOString(), page: String(query.page), size: '20' })
  const res = await request<{ events: Page<TelemetryItem> }>(`/vehicles/${id}/telemetry?${params}`, { signal })
  return res.events
}
