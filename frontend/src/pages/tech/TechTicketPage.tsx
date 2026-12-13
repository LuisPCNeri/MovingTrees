import { useCallback, useState } from 'react'
import { TechnicianLayout } from '../../components/AdminLayout'
import { DetailList } from '../../components/Details'
import { BUTTON_PRIMARY } from '../../components/styles'
import { DeadlineTag } from '../../components/TicketDeadline'
import { InterventionList, TicketPhoto } from '../../components/TicketParts'
import { useLoad } from '../../components/useLoad'
import { dateTime } from '../../format'
import { deadlineState, faultName, listInterventions, listMyTickets, SEVERITY_LABELS, TICKET_STATUS_LABELS } from '../../api/tickets'

const CARD = 'mt-4 max-w-xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm'

// GET /tickets/{id} is for operators only, so the ticket comes from the technician's own list
async function load(id: string, signal: AbortSignal) {
  const [mine, interventions] = await Promise.all([listMyTickets(signal), listInterventions(id, signal)])
  return { ticket: mine.find((t) => String(t.id) === id), interventions }
}

export function TechTicketPage({ id }: { id: string }) {
  const { data, error } = useLoad(useCallback((signal: AbortSignal) => load(id, signal), [id]))
  const [now] = useState(Date.now)
  const t = data?.ticket

  return (
    <TechnicianLayout active="My repairs" breadcrumb="Technician / My repairs">
      <a href="/tech/tickets" className="text-sm text-blue-700 hover:underline">
        ← My repairs
      </a>
      <h1 className="mt-2 text-2xl font-bold tracking-tight sm:text-3xl">Ticket #{id}</h1>

      {!data ? (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {error?.status === 404 ? 'This ticket does not exist.' : (error?.message ?? 'Loading…')}
        </p>
      ) : !t ? (
        // closed tickets leave the technician's list
        <p role="alert" className={`${CARD} text-sm text-slate-600`}>
          This ticket is closed or no longer assigned to you.
        </p>
      ) : (
        <>
          <article aria-labelledby="fault" className={CARD}>
            <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
              {SEVERITY_LABELS[t.severity]} · {TICKET_STATUS_LABELS[t.status]}
            </p>
            <h2 id="fault" className="mt-1 text-xl font-semibold">
              {faultName(t.type)}
            </h2>
            <DetailList
              items={[
                ['Vehicle', t.vehicleSerial],
                ['Hub', t.hubName ?? 'Not at a hub'],
              ]}
            />
            <p className="mt-4 text-sm text-slate-700">
              Repair by {dateTime(t.deadline)}
              <DeadlineTag state={deadlineState(t, now)} />
            </p>
            <a href={`/tech/tickets/${t.id}/intervention`} className={`mt-4 w-full ${BUTTON_PRIMARY}`}>
              Record work or close
            </a>
          </article>

          <section aria-labelledby="photo" className={CARD}>
            <h2 id="photo" className="text-lg font-semibold">
              Photo
            </h2>
            <TicketPhoto ticketId={t.id} vehicleSerial={t.vehicleSerial} />
          </section>

          <section aria-labelledby="interventions" className={CARD}>
            <h2 id="interventions" className="text-lg font-semibold">
              Interventions
            </h2>
            {data.interventions.length > 0 ? (
              <InterventionList interventions={data.interventions} />
            ) : (
              <p className="mt-3 text-sm text-slate-600">No interventions recorded yet.</p>
            )}
          </section>
        </>
      )}
    </TechnicianLayout>
  )
}
