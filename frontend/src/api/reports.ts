import { request } from './users'

export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp']
export const MAX_PHOTO_BYTES = 5 * 1024 * 1024
export const MAX_DESCRIPTION = 2000

/** POST /tickets/reports (multipart): opens a ticket for the vehicle, linked to the reporting worker. */
export function reportProblem(report: {
  vehicleId: number
  description: string
  photo: File | null
}): Promise<{ id: number; vehicleSerial: string }> {
  const body = new FormData()
  body.set('vehicleId', String(report.vehicleId))
  body.set('description', report.description)
  if (report.photo) body.set('photo', report.photo)
  return request('/tickets/reports', { method: 'POST', body })
}
