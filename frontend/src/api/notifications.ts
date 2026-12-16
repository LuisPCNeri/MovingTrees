import { alertPath } from './dashboard'
import { request, type Page } from './users'

// Mirrors the GET /notifications items in docs/api.md
export interface Notification {
  id: number
  /** e.g. VEHICLE_FAULT, whose reference is the vehicle serial */
  type: string
  reference: string
  read: boolean
  createdAt: string
}

/** The header bell asks for this: only the count of unread notifications matters. */
export const UNREAD_COUNT = '/notifications?unread=true&size=1'
/** Fired after a notification is marked read, so the bell refreshes its count. */
export const NOTIFICATIONS_READ = 'notifications-read'

export function countUnread(signal?: AbortSignal): Promise<Page<Notification>> {
  return request(UNREAD_COUNT, { signal })
}

export function listNotifications(page: number, signal?: AbortSignal): Promise<Page<Notification>> {
  return request(`/notifications?page=${page}&size=20`, { signal })
}

export async function markRead(id: number): Promise<void> {
  await request(`/notifications/${id}/read`, { method: 'PATCH' })
  dispatchEvent(new Event(NOTIFICATIONS_READ))
}

const TYPES: Record<string, (reference: string) => string> = {
  VEHICLE_FAULT: (serial) => `Fault reported on ${serial}`,
  SERVICE_HEALTH_ALERT: () => 'Service degraded: a health alert was raised',
}

/** Where a notification leads in the app; health alerts reference their backend path, /dashboard/alerts/{id}. */
export function notificationLink({ type, reference }: Notification) {
  const alert = type === 'SERVICE_HEALTH_ALERT' && reference.match(/^\/dashboard\/alerts\/(\d+)$/)
  return alert ? alertPath(alert[1]) : null
}

/** A readable line for a notification; unknown types fall back to the type name and reference. */
export const describe = ({ type, reference }: Notification) =>
  TYPES[type]?.(reference) ?? `${type.charAt(0)}${type.slice(1).toLowerCase().replaceAll('_', ' ')}: ${reference}`
