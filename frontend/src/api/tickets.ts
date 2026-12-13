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
  vehicleId?: number
  page: number
}

/** One page of the municipality's tickets, soonest deadline first. */
export function listTickets(query: TicketQuery, signal?: AbortSignal): Promise<Page<Ticket>> {
  const params = new URLSearchParams({ page: String(query.page), size: '20' })
  for (const key of ['status', 'severity', 'overdue', 'vehicleId'] as const) if (query[key]) params.set(key, String(query[key]))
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

export interface TicketEvent {
  id: number
  eventType: 'CREATED' | 'ASSIGNED' | 'STATUS_CHANGED' | 'TELEMETRY_LINKED'
  actorName: string | null
  previousStatus: TicketStatus | null
  newStatus: TicketStatus | null
  newAssigneeId: number | null
  occurredAt: string
  /** TELEMETRY_LINKED only: when the simulator reported the fault */
  telemetryEventTime: string | null
  faultType: string | null
  faultSeverity: string | null
}

export interface Intervention {
  id: number
  type: 'INSPECTION' | 'REPAIR' | 'BATTERY_REPLACEMENT'
  notes: string | null
  performedByName: string
  performedAt: string
}

// Mirrors GET /tickets/{id}: the ticket, its chronological history and interventions
export interface TicketDetails {
  ticket: Ticket & { description: string | null; reporterName: string | null }
  history: TicketEvent[]
  interventions: Intervention[]
}

/** The status each status can move to; only sequential transitions are allowed. */
export const NEXT_STATUS: Record<TicketStatus, TicketStatus | null> = {
  OPEN: 'IN_PROGRESS',
  IN_PROGRESS: 'RESOLVED',
  RESOLVED: 'CLOSED',
  CLOSED: null,
}

export function getTicket(id: string, signal?: AbortSignal): Promise<TicketDetails> {
  return request(`/tickets/${id}`, { signal })
}

export function assignTicket(id: number, technicianId: number): Promise<Ticket> {
  return request(`/tickets/${id}/assign`, json('PATCH', { technicianId }))
}

export function advanceTicket(id: number, status: TicketStatus): Promise<Ticket> {
  return request(`/tickets/${id}/status`, json('PATCH', { status }))
}

export function listTechnicians(signal?: AbortSignal): Promise<{ id: number; name: string }[]> {
  return request('/technicians', { signal })
}

const DAY = 24 * 60 * 60 * 1000
export type DeadlineState = 'overdue' | 'soon' | null

/** overdue = deadline passed and not closed; soon = less than a day left. */
export function deadlineState(t: Pick<Ticket, 'deadline' | 'status'>, now: number): DeadlineState {
  if (t.status === 'CLOSED') return null
  const left = Date.parse(t.deadline) - now
  if (left <= 0) return 'overdue'
  return left < DAY ? 'soon' : null
}

// Mirrors GET /technician/tickets items: the caller's open tickets, most urgent first, then by deadline
export interface AssignedTicket {
  id: number
  type: string
  severity: TicketSeverity
  deadline: string
  status: TicketStatus
  vehicleId: number
  vehicleSerial: string
  hubId: number | null
  hubName: string | null
}

export function listMyTickets(signal?: AbortSignal): Promise<AssignedTicket[]> {
  return request('/technician/tickets', { signal })
}

/** GET /tickets/{id}/interventions: open to the operator and the assigned technician. */
export function listInterventions(id: string, signal?: AbortSignal): Promise<Intervention[]> {
  return request(`/tickets/${id}/interventions`, { signal })
}

export type InterventionType = Intervention['type']
export const INTERVENTION_LABELS: Record<InterventionType, string> = {
  INSPECTION: 'Inspection',
  REPAIR: 'Repair',
  BATTERY_REPLACEMENT: 'Battery replacement',
}

/** POST /tickets/{id}/interventions: only the assigned technician; notes are required for a repair. */
export function recordIntervention(id: string, body: { type: InterventionType; notes: string | null }): Promise<Intervention> {
  return request(`/tickets/${id}/interventions`, json('POST', body))
}
