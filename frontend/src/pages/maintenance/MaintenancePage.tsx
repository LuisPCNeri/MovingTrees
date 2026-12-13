import { useCallback, useState } from 'react'
import { Plus } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { BUTTON_PRIMARY } from '../../components/styles'
import { Field, Select } from '../../components/form'
import { CELL } from '../../components/Table'
import { TableCard } from '../../components/TableCard'
import { DeadlineTag } from '../../components/TicketDeadline'
import { VehicleLink } from '../../components/VehicleList'
import { dateTime } from '../../format'
import {
  deadlineState,
  faultName,
  listTickets,
  SEVERITY_LABELS,
  TICKET_STATUS_LABELS,
  type Ticket,
  type TicketQuery,
} from '../../api/tickets'

const STATUS_OPTIONS = Object.entries(TICKET_STATUS_LABELS)
const SEVERITY_OPTIONS = Object.entries(SEVERITY_LABELS)

export function MaintenancePage() {
  const [query, setQuery] = useState<TicketQuery>({ status: '', severity: '', overdue: '', page: 0 })
  const load = useCallback((signal: AbortSignal) => listTickets(query, signal), [query])
  // deadlines are hours apart, so the time the page renders is precise enough
  const [now] = useState(Date.now)
  // any filter change goes back to the first page
  const filter = (change: Partial<TicketQuery>) => setQuery({ ...query, ...change, page: 0 })

  return (
    <AdminLayout active="Maintenance" breadcrumb="Municipality / Maintenance">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">Maintenance</h1>
          <p className="mt-3 text-sm text-slate-600">Tickets ordered by deadline, soonest first.</p>
        </div>
        <a href="/maintenance/new" className={BUTTON_PRIMARY}>
          <Plus className="size-4" aria-hidden />
          New ticket
        </a>
      </div>

      <div className="mt-6 grid gap-4 sm:max-w-3xl sm:grid-cols-3">
        <Field label="Status">
          <Select
            options={STATUS_OPTIONS}
            value={query.status}
            onChange={(e) => filter({ status: e.target.value as TicketQuery['status'] })}
          >
            <option value="">All statuses</option>
          </Select>
        </Field>
        <Field label="Severity">
          <Select
            options={SEVERITY_OPTIONS}
            value={query.severity}
            onChange={(e) => filter({ severity: e.target.value as TicketQuery['severity'] })}
          >
            <option value="">All severities</option>
          </Select>
        </Field>
        <Field label="Deadline">
          <Select
            options={[['true', 'Overdue only']]}
            value={query.overdue}
            onChange={(e) => filter({ overdue: e.target.value as TicketQuery['overdue'] })}
          >
            <option value="">Any deadline</option>
          </Select>
        </Field>
      </div>

      <TableCard
        title="Ticket queue"
        columns={['Ticket', 'Vehicle', 'Fault', 'Severity', 'Status', 'Deadline']}
        load={load}
        empty="No tickets match these filters."
        onPage={(page) => setQuery({ ...query, page })}
        row={(t) => <TicketRow key={t.id} ticket={t} now={now} />}
      />
    </AdminLayout>
  )
}

function TicketRow({ ticket: t, now }: { ticket: Ticket; now: number }) {
  const state = deadlineState(t, now)
  return (
    <tr className={state === 'overdue' ? 'bg-red-50!' : undefined}>
      <td className={CELL}>
        <a href={`/maintenance/${t.id}`} className="font-semibold text-blue-700 hover:underline">
          #{t.id}
        </a>
      </td>
      <td className={CELL}>
        <VehicleLink vehicle={{ id: t.vehicleId, uniqueSerial: t.vehicleSerial }} />
      </td>
      <td className={CELL}>
        {faultName(t.type)}
        {t.source === 'FIELD_REPORT' && (
          <span className="ml-2 rounded-md bg-blue-100 px-2 py-0.5 text-xs font-semibold text-blue-800">Field report</span>
        )}
      </td>
      <td className={CELL}>{SEVERITY_LABELS[t.severity]}</td>
      <td className={CELL}>{TICKET_STATUS_LABELS[t.status]}</td>
      <td className={CELL}>
        {dateTime(t.deadline)}
        <DeadlineTag state={state} />
      </td>
    </tr>
  )
}
