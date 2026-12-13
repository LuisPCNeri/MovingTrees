import { json, request, type Page } from './users'

export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED'
export type TicketSeverity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'

// Mirrors the GET /tickets items in docs/api.md
export interface Ticket {
  id: number
  vehicleId: number
  vehicleSerial: string
  /** fault type, e.g. motor_overheat */
  type: string
  severity: TicketSeverity
  deadline: string
  assigneeId: number | null
  status: TicketStatus
  /** MANUAL, TELEMETRY or FIELD_REPORT */
  source: string
  createdAt: string
  closedAt: string | null
}

export const TICKET_STATUS_LABELS: Record<TicketStatus, string> = {
  OPEN: 'Open',
  IN_PROGRESS: 'In progress',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed',
}
export const SEVERITY_LABELS: Record<TicketSeverity, string> = { LOW: 'Low', MEDIUM: 'Medium', HIGH: 'High', CRITICAL: 'Critical' }

export interface TicketQuery {
  status: TicketStatus | ''
  severity: TicketSeverity | ''
  /** 'true' = only overdue tickets */
  overdue: '' | 'true'
  page: number
}

/** One page of the municipality's tickets, soonest deadline first. */
export function listTickets(query: TicketQuery, signal?: AbortSignal): Promise<Page<Ticket>> {
  const params = new URLSearchParams({ page: String(query.page), size: '20' })
  for (const key of ['status', 'severity', 'overdue'] as const) if (query[key]) params.set(key, query[key])
  return request(`/tickets?${params}`, { signal })
}

export const FAULT_TYPES = ['motor_overheat', 'battery_failure', 'gps_failure', 'brake_failure', 'lock_failure'] as const

/** motor_overheat → Motor overheat, gps_failure → GPS failure */
export const faultName = (type: string) => `${type.charAt(0).toUpperCase()}${type.slice(1).replaceAll('_', ' ')}`.replace(/^Gps\b/, 'GPS')

/** The backend's default repair window per severity (docs/api.md); a saved municipal rule may override it. */
export const DEFAULT_REPAIR_HOURS: Record<TicketSeverity, number> = { LOW: 72, MEDIUM: 24, HIGH: 8, CRITICAL: 2 }

export interface NewTicket {
  vehicleId: number
  type: (typeof FAULT_TYPES)[number]
  severity: TicketSeverity
}

/** POST /tickets: an OPEN manual ticket; the reply carries the deadline the backend set. */
export function createTicket(body: NewTicket): Promise<Ticket> {
  return request('/tickets', json('POST', body))
}
