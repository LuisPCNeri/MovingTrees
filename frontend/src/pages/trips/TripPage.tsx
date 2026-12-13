import { useCallback } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Breadcrumb, DetailList } from '../../components/Details'
import { useLoad } from '../../components/useLoad'
import { dateTime, duration, money } from '../../format'
import { useHubs } from '../../api/hubs'
import { getTrip, getTripCharges, type TripCharges } from '../../api/trips'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

export function TripPage({ id }: { id: string }) {
  const { data: trip, error } = useLoad(useCallback((signal: AbortSignal) => getTrip(id, signal), [id]))
  const charges = useLoad(useCallback((signal: AbortSignal) => getTripCharges(id, signal), [id]))
  const hubs = useHubs()
  const hubName = (hubId: number | null) => hubs.list?.find((h) => h.id === hubId)?.name ?? ''
  // 400 = id is not a number, 404 = missing or from another municipality
  const notFound = error?.status === 404 || error?.status === 400

  return (
    <FieldWorkerLayout active="Trip history" breadcrumb="Field worker / Trip history">
      <h1 className="text-3xl font-bold tracking-tight">{notFound ? 'Trip not found' : 'Trip'}</h1>
      <Breadcrumb href="/trips" parent="Trip history" current={trip?.vehicleCode ?? `#${id}`} />

      {trip ? (
        <>
          <article aria-labelledby="trip" className={CARD}>
            <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
              {trip.status === 'ACTIVE' ? 'In progress' : 'Completed'}
            </p>
            <h2 id="trip" className="mt-2 text-xl font-semibold">
              {trip.vehicleCode}
            </h2>
            <DetailList
              items={[
                ['Started', dateTime(trip.startedAt)],
                ['Ended', trip.endedAt ? dateTime(trip.endedAt) : 'Still in progress'],
                ['From', hubName(trip.originHubId)],
                ['To', trip.endHubId ? hubName(trip.endHubId) : '—'],
                ['Duration', duration(Math.round(trip.durationSeconds / 60))],
                ['Distance', trip.distanceKm === null ? 'Not recorded' : `${trip.distanceKm} km`],
              ]}
            />
          </article>
          <section aria-labelledby="charges" className={CARD}>
            <h2 id="charges" className="text-lg font-semibold">
              Charges
            </h2>
            {charges.data ? (
              <Charges charges={charges.data} />
            ) : (
              <p role={charges.error ? 'alert' : 'status'} className="mt-4 text-sm text-slate-600">
                {charges.error?.message ?? 'Loading…'}
              </p>
            )}
          </section>
        </>
      ) : (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {notFound ? 'This trip does not exist or is not yours.' : (error?.message ?? 'Loading…')}
        </p>
      )}
    </FieldWorkerLayout>
  )
}

/** Deposit, overtime and total on separate lines; charged to the worker's team. */
function Charges({ charges }: { charges: TripCharges }) {
  if (!charges.deposit && !charges.overtime) return <p className="mt-4 text-sm text-slate-600">No charges were recorded for this trip.</p>
  return (
    <dl className="mt-4 divide-y divide-slate-100 text-sm">
      <div className="flex justify-between py-2">
        <dt>Deposit</dt>
        <dd className="tabular-nums">{money(charges.deposit)}</dd>
      </div>
      <div className={`flex justify-between py-2 ${charges.overtime ? 'font-medium text-amber-800' : ''}`}>
        <dt>Overtime</dt>
        <dd className="tabular-nums">{money(charges.overtime)}</dd>
      </div>
      <div className="flex justify-between py-2 font-semibold">
        <dt>Total</dt>
        <dd className="tabular-nums">{money(charges.total)}</dd>
      </div>
    </dl>
  )
}
