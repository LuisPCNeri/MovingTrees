import { useCallback, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Field, Select } from '../../components/form'
import { FIELD } from '../../components/styles'
import { CELL } from '../../components/Table'
import { TableCard } from '../../components/TableCard'
import { useTeams } from '../../api/useTeams'
import { LEDGER_TYPES, listPayments } from '../../api/paymentHistory'
import { dateTime, euros } from '../../format'

/** Local midnight of a yyyy-mm-dd day as an ISO instant, `days` later. */
const startOf = (day: string, days = 0) => {
  const d = new Date(`${day}T00:00`)
  d.setDate(d.getDate() + days)
  return d.toISOString()
}

export function PaymentsPage() {
  const teams = useTeams()
  const [teamId, setTeamId] = useState('')
  const [fromDay, setFromDay] = useState('')
  const [toDay, setToDay] = useState('')
  const [page, setPage] = useState(0)
  const invalid = !!fromDay && !!toDay && fromDay > toDay
  // the period includes the whole "to" day, and the API's `to` is exclusive
  const from = fromDay && startOf(fromDay)
  const to = toDay && startOf(toDay, 1)
  const load = useCallback((signal: AbortSignal) => listPayments({ teamId, from, to, page }, signal), [teamId, from, to, page])

  // any filter change goes back to the first page
  const filter = (set: (value: string) => void) => (e: { target: { value: string } }) => {
    set(e.target.value)
    setPage(0)
  }

  return (
    <AdminLayout active="Payments" breadcrumb="Municipality / Payments">
      <h1 className="text-3xl font-bold tracking-tight">Payments</h1>
      <p className="mt-3 text-sm text-slate-600">
        Deposits and overtime charged to your municipality's teams.{' '}
        <a href="/admin/payments/config" className="font-semibold text-brand hover:underline">
          Payment settings
        </a>
      </p>

      <div className="mt-6 grid max-w-3xl items-start gap-4 sm:grid-cols-3">
        <Field label="Team" error={teams.error}>
          <Select options={teams.options} value={teamId} onChange={filter(setTeamId)}>
            <option value="">All teams</option>
          </Select>
        </Field>
        <Field label="From">
          <input type="date" value={fromDay} onChange={filter(setFromDay)} className={`px-3 ${FIELD}`} />
        </Field>
        <Field label="To" error={invalid ? 'Choose a date on or after the start.' : undefined}>
          <input type="date" value={toDay} min={fromDay} onChange={filter(setToDay)} aria-invalid={invalid} className={`px-3 ${FIELD}`} />
        </Field>
      </div>

      {!invalid && (
        <TableCard
          title="Payment history"
          columns={['Date', 'Team', 'Worker', 'Vehicle', 'Type', 'Amount']}
          load={load}
          empty="No payments for these filters."
          onPage={setPage}
          row={(p) => (
            <tr key={p.id}>
              <td className={CELL}>
                <a href={`/admin/payments/${p.id}`} className="font-semibold text-blue-700 hover:underline">
                  {dateTime(p.date)}
                </a>
              </td>
              <td className={CELL}>{p.teamName}</td>
              <td className={CELL}>{p.workerName}</td>
              <td className={CELL}>{p.vehicleSerial}</td>
              <td className={CELL}>{LEDGER_TYPES[p.type]}</td>
              <td className={`${CELL} tabular-nums`}>
                {euros(Math.round(p.amount * 100))}
                {p.testTransaction && <span className="ml-2 rounded bg-slate-100 px-1.5 py-0.5 text-slate-600">Test</span>}
              </td>
            </tr>
          )}
        />
      )}
    </AdminLayout>
  )
}
