import { useState } from 'react'
import { TechnicianLayout } from '../../components/AdminLayout'
import { DeadlineTag } from '../../components/TicketDeadline'
import { useLoad } from '../../components/useLoad'
import { dateTime } from '../../format'
import { deadlineState, faultName, listMyTickets, SEVERITY_LABELS, TICKET_STATUS_LABELS, type AssignedTicket } from '../../api/tickets'

const SEVERITY_COLORS = {
  CRITICAL: 'border-l-red-600',
  HIGH: 'border-l-orange-500',
  MEDIUM: 'border-l-amber-400',
  LOW: 'border-l-slate-300',
}

export function TechTicketsPage() {
  const { data, error } = useLoad(listMyTickets)
  const [now] = useState(Date.now)

  return (
    <TechnicianLayout active="My repairs" breadcrumb="Technician / My repairs">
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">My repairs</h1>
      <p className="mt-2 text-sm text-slate-600">Most urgent first, then by repair deadline.</p>

      {!data ? (
        <p role={error ? 'alert' : 'status'} className="mt-6 text-sm text-slate-600">
          {error?.message ?? 'Loading…'}
        </p>
      ) : data.length === 0 ? (
        <p className="mt-6 rounded-xl border border-dashed border-slate-300 bg-white p-6 text-center text-sm text-slate-600">
          No assigned repairs. New tickets assigned to you will show up here.
        </p>
      ) : (
        <ol aria-label="Assigned tickets" className="mt-6 flex max-w-xl flex-col gap-3">
          {data.map((t) => (
            <TicketCard key={t.id} ticket={t} now={now} />
          ))}
        </ol>
      )}
    </TechnicianLayout>
  )
}

function TicketCard({ ticket: t, now }: { ticket: AssignedTicket; now: number }) {
  return (
    <li className={`rounded-xl border border-l-4 border-slate-200 bg-white p-4 shadow-sm ${SEVERITY_COLORS[t.severity]}`}>
      <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
        {SEVERITY_LABELS[t.severity]} · {TICKET_STATUS_LABELS[t.status]} · #{t.id}
      </p>
      <a href={`/tech/tickets/${t.id}`} className="mt-1 block text-base font-semibold text-blue-700 hover:underline">
        {faultName(t.type)} on {t.vehicleSerial}
      </a>
      <p className="mt-1 text-sm text-slate-600">{t.hubName ?? 'Not at a hub'}</p>
      <p className="mt-2 text-sm text-slate-700">
        Repair by {dateTime(t.deadline)}
        <DeadlineTag state={deadlineState(t, now)} />
      </p>
    </li>
  )
}
