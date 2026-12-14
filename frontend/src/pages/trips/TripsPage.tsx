import { useCallback, useState } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Field, Select } from '../../components/form'
import { PeriodFields } from '../../components/PeriodFields'
import { CELL } from '../../components/Table'
import { TableCard } from '../../components/TableCard'
import { useLoad } from '../../components/useLoad'
import { dateTime, duration, money } from '../../format'
import { periodBounds, type Period } from '../../period'
import { useHubs } from '../../api/hubs'
import { getTrip, listActiveTrips, listPastTrips } from '../../api/trips'

const CARD = 'mt-4 rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

export function TripsPage() {
  return (
    <FieldWorkerLayout active="Trip history" breadcrumb="Field worker / Trip history">
      <h1 className="text-3xl font-bold tracking-tight">My trips</h1>
      <ActiveTrip />
      <PastTrips />
    </FieldWorkerLayout>
  )
}

function ActiveTrip() {
  const { data, error } = useLoad(listActiveTrips)
  const trip = data?.content[0]
  return (
    <section aria-labelledby="active" className="mt-6 max-w-5xl">
      <h2 id="active" className="text-lg font-semibold">
        In progress
      </h2>
      {trip ? (
        <article aria-label={`Active trip on ${trip.vehicleCode}`} className={`${CARD} flex flex-wrap items-center justify-between gap-4`}>
          <div>
            <p className="font-semibold">
              {trip.vehicleName} · {trip.vehicleCode}
            </p>
            <p className="mt-1 text-sm text-slate-600">
              From {trip.hubName} since {dateTime(trip.startAt)} · Deposit held {money(trip.depositCharge)}
            </p>
          </div>
          <a href="/trips/active" className="text-sm font-semibold text-brand hover:underline">
            Go to the active trip
          </a>
        </article>
      ) : (
        <p role={error ? 'alert' : undefined} className={`${CARD} text-sm text-slate-600`}>
          {error?.message ?? (data ? 'No trip in progress.' : 'Loading…')}
        </p>
      )}
    </section>
  )
}

function PastTrips() {
  const hubs = useHubs()
  const [hubId, setHubId] = useState('')
  const [period, setPeriod] = useState<Period>({ fromDay: '', toDay: '' })
  const [page, setPage] = useState(0)
  const { from, to, invalid } = periodBounds(period)
  const load = useCallback((signal: AbortSignal) => listPastTrips({ hubId, from, to, page }, signal), [hubId, from, to, page])

  // any filter change goes back to the first page
  function filter(apply: () => void) {
    apply()
    setPage(0)
  }

  return (
    <section aria-labelledby="past" className="mt-8 max-w-5xl">
      <h2 id="past" className="text-lg font-semibold">
        Past trips
      </h2>
      <div className="mt-4 grid items-start gap-4 sm:grid-cols-3">
        <Field label="Hub" error={hubs.error}>
          <Select options={hubs.options} value={hubId} onChange={(e) => filter(() => setHubId(e.target.value))}>
            <option value="">All hubs</option>
          </Select>
        </Field>
        <PeriodFields period={period} onChange={(p) => filter(() => setPeriod(p))} />
      </div>

      {!invalid && (
        <TableCard
          title="Completed trips"
          columns={['Vehicle', 'Hub', 'Started', 'Duration', 'Distance', 'Deposit', 'Overtime', 'Total']}
          load={load}
          empty="No past trips for these filters."
          onPage={setPage}
          row={(t) => (
            <tr key={t.id}>
              <td className={CELL}>
                <a href={`/trips/${t.id}`} className="font-semibold text-blue-700 hover:underline">
                  {t.vehicleCode}
                </a>{' '}
                · {t.vehicleName}
              </td>
              <td className={CELL}>{t.hubName}</td>
              <td className={CELL}>{dateTime(t.startAt)}</td>
              <td className={CELL}>{t.endAt ? duration(Math.round((Date.parse(t.endAt) - Date.parse(t.startAt)) / 60_000)) : ''}</td>
              <td className={CELL}>
                <Distance tripId={t.id} />
              </td>
              <td className={`${CELL} tabular-nums`}>{money(t.depositCharge)}</td>
              <td className={`${CELL} tabular-nums`}>{money(t.overtimeCharge)}</td>
              <td className={`${CELL} font-semibold tabular-nums`}>{money(t.totalCharge)}</td>
            </tr>
          )}
        />
      )}
    </section>
  )
}

/** The list has no distance, so each row asks for its trip's details. */
function Distance({ tripId }: { tripId: number }) {
  const { data, error } = useLoad(useCallback((signal: AbortSignal) => getTrip(tripId, signal), [tripId]))
  if (error) return <span className="text-slate-500">Unavailable</span>
  if (!data) return <span className="text-slate-500">…</span>
  return <>{data.distanceKm === null ? 'Not recorded' : `${data.distanceKm} km`}</>
}
