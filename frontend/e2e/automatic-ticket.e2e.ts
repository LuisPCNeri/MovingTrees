import { expect, test } from '@playwright/test'
import { NOW, brakeTicket, mockReservationsApi, mockTicketsApi, reserveForAnHour } from './ticketsApi'
import { cover } from './xray'

const minutes = (n: number) => new Date(Date.parse(NOW) + n * 60_000).toISOString()
const fault = (id: number, severity: string, at: string) => ({
  id,
  eventType: 'TELEMETRY_LINKED',
  actorName: null,
  previousStatus: null,
  newStatus: null,
  newAssigneeId: null,
  occurredAt: at,
  telemetryEventTime: at,
  faultType: 'brake_failure',
  faultSeverity: severity,
})

// SC-21: a simulator brake fault opens a ticket for André, Paulo cannot reserve the vehicle until André closes it
test('an automatic ticket blocks the vehicle until it is closed', async ({ browser }, testInfo) => {
  cover(testInfo, 'MT-49')
  const andre = await (await browser.newContext()).newPage()
  const paulo = await (await browser.newContext()).newPage()
  const { tickets, history } = await mockTicketsApi(andre)
  await mockReservationsApi(paulo, tickets)

  // the simulator reports the same brake fault three times: one ticket, every event in its history
  tickets.push(brakeTicket(null))
  history.set(1, [
    { ...fault(1, 'medium', NOW), eventType: 'CREATED', newStatus: 'OPEN', faultType: null, faultSeverity: null, telemetryEventTime: null },
    fault(2, 'medium', NOW),
    fault(3, 'medium', minutes(2)),
    fault(4, 'high', minutes(4)),
  ])

  await andre.goto('/maintenance')
  await expect(andre.getByRole('row', { name: /^#1 / })).toContainText('Brake failureAutomatic')
  await andre.getByRole('link', { name: '#1' }).click()
  await expect(andre.getByRole('heading', { name: /^Brake failure on/ })).toHaveText('Brake failure on MT-001Automatic')
  const faults = andre.getByRole('region', { name: 'History' }).getByRole('listitem').filter({ hasText: 'Telemetry fault' })
  await expect(faults).toHaveCount(3)
  await expect(faults.last()).toContainText('Telemetry fault: Brake failure (high), detected 13 Dec 2026')

  await reserveForAnHour(paulo)
  await expect(paulo.getByRole('alert')).toHaveText('Reservation rejectedvehicle has an open maintenance ticket')

  await andre.getByLabel('Technician').selectOption({ label: 'Pedro Santos' })
  await andre.getByRole('button', { name: 'Assign' }).click()
  for (const [action, status] of [
    ['Start work', 'In progress'],
    ['Mark as resolved', 'Resolved'],
    ['Close ticket', 'Closed'],
  ]) {
    await andre.getByRole('button', { name: action }).click()
    await expect(andre.getByRole('article')).toContainText(`High · ${status}`)
  }

  await reserveForAnHour(paulo)
  await expect(paulo).toHaveURL(/\/reservations\/42$/)
})
