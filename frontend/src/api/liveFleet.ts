import { request } from './users'
import type { VehicleStatus } from './fleetVehicles'

// Mirrors LiveVehicleResponse; the telemetry fields stay null until the vehicle reports them
export interface LiveVehicle {
  id: number
  uniqueSerial: string
  status: VehicleStatus
  hub: { id: number; name: string } | null
  batteryPercent: number | null
  latitude: number | null
  longitude: number | null
  locked: boolean | null
  lastSeenAt: string | null
}

/** Every vehicle of the caller's municipality with its latest telemetry, by serial. */
export function getLiveFleet(signal?: AbortSignal): Promise<LiveVehicle[]> {
  return request('/fleet/live', { signal })
}

/** Server-sent `vehicle-update` events, each a whole LiveVehicle; the browser reconnects and resumes on its own. */
export const openLiveFleetStream = () => new EventSource('/api/fleet/live/stream')
