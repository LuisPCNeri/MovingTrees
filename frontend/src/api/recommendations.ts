import { json, request } from './users'

export interface TaskRequirements {
  hubId: number
  loadKg: number
  distanceKm: number
}

// Mirrors RecommendationResponse
export interface Recommendations {
  /** suitable vehicles, best first */
  vehicles: { id: number; uniqueSerial: string; type: string; batteryPercent: number | null; maxLoadKg: number; autonomyKm: number }[]
  /** the requirements no available vehicle meets, when there are no vehicles */
  unmet: ('loadKg' | 'distanceKm')[]
  /** why nothing was suggested; null when there are vehicles */
  message: string | null
}

export function recommend(task: TaskRequirements): Promise<Recommendations> {
  return request('/recommendations', json('POST', task))
}
