import { useCallback, useState, type ReactNode } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner, Field, Select } from '../../components/form'
import { PeriodFields } from '../../components/PeriodFields'
import { useLoad } from '../../components/useLoad'
import { date } from '../../format'
import { periodBounds, type Period } from '../../period'
import { getHubDistribution, getKpis, getRepairTime, type DashboardQuery, type HubCount, type Kpis } from '../../api/dashboard'

const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const pct = (n: number) => `${Math.round(n * 10) / 10}%`

export function DashboardPage() {
  // every hub of the municipality, for the filter: administrators cannot list hubs, but the unfiltered distribution names them all
  const hubs = useLoad(useCallback((signal: AbortSignal) => getHubDistribution('', signal), []))
  const [hubId, setHubId] = useState('')
  const [period, setPeriod] = useState<Period>({ fromDay: '', toDay: '' })
  const { from, to, invalid } = periodBounds(period)
  // the backend takes both ends of the period or neither
  const half = !!from !== !!to

  return (
    <AdminLayout active="Analytics" breadcrumb="Municipality / Analytics">
      <h1 className="text-3xl font-bold tracking-tight">Analytics</h1>
      <p className="mt-3 text-sm text-slate-600">How the fleet is used and kept available. Without dates, the whole history is shown.</p>

      <div className="mt-6 grid max-w-4xl items-start gap-4 sm:grid-cols-3">
        <Field label="Hub" error={hubs.error?.message}>
          <Select
            options={(hubs.data ?? []).map((h) => [String(h.hubId), h.hubName])}
            value={hubId}
            onChange={(e) => setHubId(e.target.value)}
          >
            <option value="">All hubs</option>
          </Select>
        </Field>
        <PeriodFields period={period} onChange={setPeriod} />
      </div>
      {half && <p className="mt-2 text-sm text-slate-500">Choose both dates to filter by period.</p>}

      {!invalid && !half && <Results query={{ from, to, hubId }} />}
    </AdminLayout>
  )
}

function Results({ query }: { query: DashboardQuery }) {
  const { from, to, hubId } = query
  const { data, error } = useLoad(
    useCallback(
      (signal: AbortSignal) =>
        Promise.all([getKpis({ from, to, hubId }, signal), getRepairTime({ from, to, hubId }, signal), getHubDistribution(hubId, signal)]),
      [from, to, hubId],
    ),
  )
  if (error) return <Banner tone="error">{error.message}</Banner>
  if (!data) return <p className="mt-8 text-sm text-slate-500">Loading…</p>
  const [kpis, repair, distribution] = data
  const trips = kpis.tripsPerDay.reduce((sum, d) => sum + d.tripCount, 0)

  return (
    <>
      <section aria-label="Key figures" className="mt-8 grid max-w-6xl gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Kpi label="Utilization" value={pct(kpis.utilizationPercent)} />
        <Kpi label="Availability" value={kpis.availabilityPercent === null ? 'No data' : pct(kpis.availabilityPercent)}>
          <TargetTag kpis={kpis} />
        </Kpi>
        <Kpi
          label="Average repair time"
          value={repair.averageRepairTimeHours === null ? 'No repairs' : `${Math.round(repair.averageRepairTimeHours * 10) / 10} h`}
        >
          <p className="mt-2 text-xs text-slate-500">
            {repair.closedTicketCount === 1 ? '1 ticket closed' : `${repair.closedTicketCount} tickets closed`}
          </p>
        </Kpi>
        <Kpi label="Trips" value={String(trips)} />
      </section>

      <div className="mt-6 grid max-w-6xl gap-4 lg:grid-cols-2">
        <Bars
          title="Trips per day"
          empty="No trips in this period."
          rows={kpis.tripsPerDay.map((d) => [date.format(new Date(`${d.day}T00:00`)), d.tripCount])}
        />
        <Bars
          title="Vehicles per hub"
          empty="No vehicles at hubs yet."
          rows={distribution.map((h: HubCount) => [h.hubName, h.vehicleCount])}
        />
      </div>
    </>
  )
}

function Kpi({ label, value, children }: { label: string; value: string; children?: ReactNode }) {
  return (
    <div className={CARD}>
      <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">{label}</p>
      <p className="mt-2 text-3xl font-semibold text-slate-900">{value}</p>
      {children}
    </div>
  )
}

/** Availability against the municipal target: met, not met, or not measurable without a fleet. */
function TargetTag({ kpis }: { kpis: Kpis }) {
  const target = `target ${kpis.availabilityTargetPercent}%`
  if (kpis.availabilityTargetMet === null) return <p className="mt-2 text-xs text-slate-500">No fleet to measure · {target}</p>
  return kpis.availabilityTargetMet ? (
    <p className="mt-2 inline-block rounded-md bg-green-100 px-2 py-0.5 text-xs font-semibold text-green-800">Target met · {target}</p>
  ) : (
    <p className="mt-2 inline-block rounded-md bg-red-100 px-2 py-0.5 text-xs font-semibold text-red-800">Target not met · {target}</p>
  )
}

/** A labelled horizontal bar per row, scaled to the largest value. */
function Bars({ title, empty, rows }: { title: string; empty: string; rows: [label: string, value: number][] }) {
  const max = Math.max(1, ...rows.map(([, v]) => v))
  return (
    <section aria-label={title} className={CARD}>
      <h2 className="text-lg font-semibold">{title}</h2>
      {rows.length === 0 ? (
        <p className="mt-4 text-sm text-slate-500">{empty}</p>
      ) : (
        <ul className="mt-4 space-y-2 text-sm">
          {rows.map(([label, value]) => (
            <li key={label} className="grid grid-cols-[8rem_1fr_3rem] items-center gap-3">
              <span className="truncate text-slate-700">{label}</span>
              <span className="h-3 rounded-full bg-slate-100" aria-hidden>
                <span className="block h-full rounded-full bg-brand" style={{ width: `${(value / max) * 100}%` }} />
              </span>
              <span className="text-right font-medium text-slate-900">{value}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
