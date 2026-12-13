import { useCallback, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb, DetailList } from '../../components/Details'
import { Banner, Field, Select } from '../../components/form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY } from '../../components/styles'
import { DeadlineTag, SourceTag } from '../../components/TicketDeadline'
import { useLoad } from '../../components/useLoad'
import { VehicleLink } from '../../components/VehicleList'
import { dateTime } from '../../format'
import { useNamedList } from '../../api/useNamedList'
import {
  advanceTicket,
  deadlineState,
  assignTicket,
  faultName,
  getTicket,
  listTechnicians,
  NEXT_STATUS,
  SEVERITY_LABELS,
  TICKET_STATUS_LABELS,
  type TicketDetails,
  type TicketEvent,
  type TicketStatus,
} from '../../api/tickets'

const CARD = 'mt-6 max-w-3xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const ACTIONS: Partial<Record<TicketStatus, string>> = { IN_PROGRESS: 'Start work', RESOLVED: 'Mark as resolved', CLOSED: 'Close ticket' }
const INTERVENTIONS = { INSPECTION: 'Inspection', REPAIR: 'Repair', BATTERY_REPLACEMENT: 'Battery replacement' }

export function TicketPage({ id }: { id: string }) {
  const { data, setData, error } = useLoad(useCallback((signal: AbortSignal) => getTicket(id, signal), [id]))
  // 400 = id is not a number, 404 = missing or from another municipality
  const notFound = error?.status === 404 || error?.status === 400

  return (
    <AdminLayout active="Maintenance" breadcrumb="Municipality / Maintenance">
      <h1 className="text-3xl font-bold tracking-tight">{notFound ? 'Ticket not found' : `Ticket #${id}`}</h1>
      <Breadcrumb href="/maintenance" parent="Maintenance" current={`#${id}`} />

      {data ? (
        // after an action the ticket and its history reload from the backend
        <Ticket details={data} onChange={() => getTicket(id).then(setData)} />
      ) : (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {notFound ? 'This ticket does not exist or belongs to another municipality.' : (error?.message ?? 'Loading…')}
        </p>
      )}
    </AdminLayout>
  )
}

function Ticket({
  details: { ticket: t, history, interventions },
  onChange,
}: {
  details: TicketDetails
  onChange: () => Promise<unknown>
}) {
  const technicians = useNamedList(listTechnicians, 'technicians')
  const [technicianId, setTechnicianId] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [now] = useState(Date.now)
  const next = NEXT_STATUS[t.status]
  const technicianName = (id: number | null) => technicians.list?.find((p) => p.id === id)?.name ?? (id ? `Technician #${id}` : '')

  async function run(action: () => Promise<unknown>) {
    setBusy(true)
    setError(null)
    try {
      await action()
      await onChange()
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <article aria-labelledby="ticket" className={CARD}>
        <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
          {SEVERITY_LABELS[t.severity]} · {TICKET_STATUS_LABELS[t.status]}
        </p>
        <h2 id="ticket" className="mt-2 text-xl font-semibold">
          {faultName(t.type)} on <VehicleLink vehicle={{ id: t.vehicleId, uniqueSerial: t.vehicleSerial }} />
          <SourceTag source={t.source} />
        </h2>
        <p className="mt-2 text-sm text-slate-700">
          Repair by {dateTime(t.deadline)}
          <DeadlineTag state={deadlineState(t, now)} />
        </p>
        <DetailList
          items={[
            ['Opened', dateTime(t.createdAt)],
            ['Assigned to', t.assigneeId ? technicianName(t.assigneeId) : 'Nobody yet'],
          ]}
        />

        {next ? (
          <div className="mt-6 grid items-end gap-4 border-t border-slate-200 pt-5 sm:grid-cols-[1fr_auto_auto]">
            <Field label="Technician" error={technicians.error}>
              <Select options={technicians.options} value={technicianId} onChange={(e) => setTechnicianId(e.target.value)}>
                <option value="" disabled>
                  Choose a technician
                </option>
              </Select>
            </Field>
            <button
              type="button"
              disabled={busy || !technicianId}
              onClick={() => void run(() => assignTicket(t.id, Number(technicianId)))}
              className={`h-11 ${BUTTON_SECONDARY}`}
            >
              {t.assigneeId ? 'Reassign' : 'Assign'}
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={() => void run(() => advanceTicket(t.id, next))}
              className={`h-11 ${BUTTON_PRIMARY}`}
            >
              {ACTIONS[next]}
            </button>
          </div>
        ) : (
          <p className="mt-6 border-t border-slate-200 pt-5 text-sm text-slate-600">This ticket is closed.</p>
        )}
        {error && <Banner tone="error">{error}</Banner>}
      </article>

      {t.source === 'FIELD_REPORT' && <Report ticket={t} />}

      <section aria-labelledby="history" className={CARD}>
        <h2 id="history" className="text-lg font-semibold">
          History
        </h2>
        <ol className="mt-4 space-y-3 border-l-2 border-slate-200 pl-4 text-sm">
          {history.map((e) => (
            <li key={e.id}>
              <p className="font-medium text-slate-900">{describe(e, technicianName)}</p>
              <p className="text-xs text-slate-500">
                {dateTime(e.occurredAt)}
                {e.actorName && ` · ${e.actorName}`}
              </p>
            </li>
          ))}
        </ol>
      </section>

      {interventions.length > 0 && (
        <section aria-labelledby="interventions" className={CARD}>
          <h2 id="interventions" className="text-lg font-semibold">
            Interventions
          </h2>
          <ul className="mt-4 space-y-3 text-sm">
            {interventions.map((i) => (
              <li key={i.id}>
                <p className="font-medium text-slate-900">
                  {INTERVENTIONS[i.type]}
                  {i.notes && `: ${i.notes}`}
                </p>
                <p className="text-xs text-slate-500">
                  {dateTime(i.performedAt)} · {i.performedByName}
                </p>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  )
}

function Report({ ticket: t }: { ticket: TicketDetails['ticket'] }) {
  // the ticket does not say whether a photo was attached, so a failed load (404) shows the placeholder
  const [noPhoto, setNoPhoto] = useState(false)
  return (
    <section aria-labelledby="report" className={CARD}>
      <h2 id="report" className="text-lg font-semibold">
        Field report
      </h2>
      <DetailList
        items={[
          ['Vehicle', `${t.vehicleSerial} (vehicle #${t.vehicleId})`],
          ['Reported by', t.reporterName ?? 'Unknown'],
          ['Reported', dateTime(t.createdAt)],
        ]}
      />
      <blockquote className="mt-4 border-l-4 border-slate-200 pl-3 text-sm whitespace-pre-line text-slate-700">{t.description}</blockquote>
      {noPhoto ? (
        <p className="mt-4 rounded-lg border border-dashed border-slate-300 p-6 text-center text-sm text-slate-500">No photo attached.</p>
      ) : (
        <img
          src={`/api/tickets/${t.id}/photo`}
          alt={`Photo reported for ${t.vehicleSerial}`}
          onError={() => setNoPhoto(true)}
          className="mt-4 max-h-96 rounded-lg border border-slate-200 object-contain"
        />
      )}
    </section>
  )
}

function describe(e: TicketEvent, technicianName: (id: number | null) => string) {
  switch (e.eventType) {
    case 'CREATED':
      return 'Ticket opened'
    case 'ASSIGNED':
      return `Assigned to ${technicianName(e.newAssigneeId)}`
    case 'STATUS_CHANGED':
      return `${e.previousStatus ? TICKET_STATUS_LABELS[e.previousStatus] : ''} → ${e.newStatus ? TICKET_STATUS_LABELS[e.newStatus] : ''}`
    case 'TELEMETRY_LINKED':
      return `Telemetry fault: ${faultName(e.faultType ?? '')}${e.faultSeverity ? ` (${e.faultSeverity.toLowerCase()})` : ''}${
        e.telemetryEventTime ? `, detected ${dateTime(e.telemetryEventTime)}` : ''
      }`
  }
}
