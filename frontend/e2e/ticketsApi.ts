import type { Page } from '@playwright/test'
import { VEHICLES } from './fleet'
import { routePaged } from './paged'

export const NOW = '2026-12-13T12:00:00Z'
export const TECHNICIANS = [
  { id: 5, name: 'Pedro Santos', username: 'pedro', teamId: 1 },
  { id: 6, name: 'Rui Costa', username: 'rui', teamId: 1 },
]
const HOURS = { LOW: 72, MEDIUM: 24, HIGH: 8, CRITICAL: 2 }
const NEXT: Record<string, string> = { OPEN: 'IN_PROGRESS', IN_PROGRESS: 'RESOLVED', RESOLVED: 'CLOSED' }

/** Ticket #1: the HIGH brake fault the simulator reported on MT-001, due 8 hours after NOW. */
export const brakeTicket = (assigneeId: number | null) => ({
  id: 1,
  vehicleId: 1,
  vehicleSerial: 'MT-001',
  type: 'brake_failure',
  severity: 'HIGH',
  deadline: new Date(Date.parse(NOW) + 8 * 3_600_000).toISOString(),
  assigneeId,
  status: 'OPEN',
  source: 'TELEMETRY',
  createdAt: NOW,
  closedAt: null,
  description: null,
  reporterName: null,
})

/**
 * Mimics the ticket endpoints over tickets kept in memory, like the backend: POST /tickets sets the deadline from the
 * severity, PATCH assign/status record history events (status only moves to the next step), GET returns both.
 * `seed` tickets already exist when the page opens; the returned state lets a test add tickets or events later.
 */
export async function mockTicketsApi(page: Page, seed: Record<string, unknown>[] = []) {
  const tickets = [...seed]
  const history = new Map<number, Record<string, unknown>[]>(seed.map((t) => [t.id as number, []]))
  const interventions = new Map<number, Record<string, unknown>[]>()
  let minutes = 0
  // each change happens a few minutes after the previous one, so the history has distinct times
  const record = (id: number, eventType: string, extra: Record<string, unknown>) =>
    history.get(id)!.push({
      id: history.get(id)!.length + 1,
      eventType,
      actorName: 'André Lopes',
      previousStatus: null,
      newStatus: null,
      newAssigneeId: null,
      occurredAt: new Date(Date.parse(NOW) + 5 * 60_000 * minutes++).toISOString(),
      faultType: null,
      faultSeverity: null,
      telemetryEventTime: null,
      ...extra,
    })

  // a seeded ticket was opened by its reporter, or by the system (no actor) for telemetry faults
  for (const t of seed) record(t.id as number, 'CREATED', { newStatus: 'OPEN', actorName: t.reporterName ?? null })
  await page.clock.setFixedTime(new Date(NOW))
  await routePaged(page, '**/api/vehicles?*', VEHICLES, () => true)
  await routePaged(page, '**/api/tickets?*', tickets, () => true)
  await page.route('**/api/technicians', (route) => route.fulfill({ json: TECHNICIANS }))
  await page.route('**/api/tickets', (route) => {
    const { vehicleId, type, severity } = route.request().postDataJSON() as {
      vehicleId: number
      type: string
      severity: keyof typeof HOURS
    }
    const ticket = {
      id: tickets.length + 1,
      vehicleId,
      vehicleSerial: VEHICLES.find((v) => v.id === vehicleId)!.uniqueSerial,
      type,
      severity,
      deadline: new Date(Date.parse(NOW) + HOURS[severity] * 3_600_000).toISOString(),
      assigneeId: null as number | null,
      status: 'OPEN',
      source: 'MANUAL',
      createdAt: NOW,
      closedAt: null,
      description: null,
      reporterName: null,
    }
    tickets.push(ticket)
    history.set(ticket.id, [])
    record(ticket.id, 'CREATED', { newStatus: 'OPEN' })
    return route.fulfill({ status: 201, json: ticket })
  })
  await page.route(/\/api\/tickets\/\d+(\/(assign|status))?$/, (route) => {
    const [, idText, action] = new URL(route.request().url()).pathname.match(/\/tickets\/(\d+)\/?(\w*)/)!
    const id = Number(idText)
    const ticket = tickets.find((t) => t.id === id)!
    if (action === 'assign') {
      ticket.assigneeId = route.request().postDataJSON().technicianId
      record(id, 'ASSIGNED', { newAssigneeId: ticket.assigneeId })
    } else if (action === 'status') {
      const status = route.request().postDataJSON().status
      if (NEXT[ticket.status as string] !== status)
        return route.fulfill({ status: 409, json: { message: 'Ticket must move to the next status' } })
      record(id, 'STATUS_CHANGED', { previousStatus: ticket.status, newStatus: status })
      ticket.status = status
    }
    return route.fulfill({ json: action ? ticket : { ticket, history: history.get(id), interventions: interventions.get(id) ?? [] } })
  })
  // the technician's side: their open tickets with the vehicle's hub, and the work they record
  await page.route('**/api/technician/tickets', (route) =>
    route.fulfill({
      json: tickets.filter((t) => t.assigneeId && t.status !== 'CLOSED').map((t) => ({ ...t, hubId: 1, hubName: 'Parque Central' })),
    }),
  )
  await page.route(/\/api\/tickets\/\d+\/interventions$/, (route) => {
    const id = Number(
      route
        .request()
        .url()
        .match(/tickets\/(\d+)/)![1],
    )
    const list = interventions.get(id) ?? []
    interventions.set(id, list)
    if (route.request().method() === 'GET') return route.fulfill({ json: list })
    const { type, notes } = route.request().postDataJSON()
    const intervention = {
      id: list.length + 1,
      ticketId: id,
      type,
      notes,
      performedById: 5,
      performedByName: 'Pedro Santos',
      performedAt: NOW,
    }
    list.push(intervention)
    return route.fulfill({ status: 201, json: intervention })
  })
  return { tickets, history }
}

/** Paulo's side of the backend: like ReservationService, any ticket not CLOSED blocks reserving its vehicle. */
export async function mockReservationsApi(page: Page, tickets: Record<string, unknown>[]) {
  await page.clock.setFixedTime(new Date(NOW))
  await page.route('**/api/vehicles/1/availability?*', (route) => route.fulfill({ json: { vehicleId: 1, bookedIntervals: [] } }))
  await page.route('**/api/reservations/immediate', (route) =>
    tickets.some((t) => t.vehicleId === 1 && t.status !== 'CLOSED')
      ? route.fulfill({
          status: 422,
          json: { message: 'Maintenance rule violated', fieldErrors: { reason: 'vehicle has an open maintenance ticket' } },
        })
      : route.fulfill({ status: 201, json: { id: 42 } }),
  )
  await page.route('**/api/reservations/42', (route) => route.fulfill({ status: 404, json: { message: 'Reservation not found' } }))
}

/** Paulo reserves vehicle 1 from now for an hour. */
export async function reserveForAnHour(page: Page) {
  await page.goto('/vehicles/1/reserve')
  const collection = await page.getByLabel('Collection').inputValue()
  const back = new Date(new Date(collection).getTime() + 3_600_000).toLocaleString('sv').slice(0, 16).replace(' ', 'T')
  await page.getByLabel(/^Expected return/).fill(back)
  await page.getByRole('button', { name: 'Confirm reservation' }).click()
}
