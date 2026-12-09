import { useCallback, useEffect, useState } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Breadcrumb } from '../../components/Details'
import { ReservationStatusBadge } from '../../components/ReservationStatusBadge'
import { ReservationSummary } from '../../components/ReservationSummary'
import { StatusHistory } from '../../components/StatusHistory'
import { useLoad } from '../../components/useLoad'
import { RESERVATION_OUTCOMES, getReservation, listReservationHistory, type Reservation } from '../../api/reservations'
import { dateTime, time } from '../../format'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

export function ReservationPage({ id }: { id: string }) {
  const { data: reservation, error } = useLoad(useCallback((signal: AbortSignal) => getReservation(id, signal), [id]))
  // 400 = id is not a number, 404 = missing or from another municipality
  const notFound = error?.status === 404 || error?.status === 400

  return (
    <FieldWorkerLayout active="My reservations" breadcrumb="Field worker / My reservations">
      <h1 className="text-3xl font-bold tracking-tight">{notFound ? 'Reservation not found' : 'Reservation'}</h1>
      <Breadcrumb href="/reservations" parent="My reservations" current={reservation?.vehicleCode ?? id} />

      {reservation ? (
        <>
          <ReservationCard reservation={reservation} />
          <section aria-labelledby="history" className={CARD}>
            <h2 id="history" className="text-lg font-semibold">
              History
            </h2>
            <ReservationHistory reservationId={reservation.id} />
          </section>
        </>
      ) : (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {notFound ? 'This reservation does not exist or is not yours.' : (error?.message ?? 'Loading…')}
        </p>
      )}
    </FieldWorkerLayout>
  )
}

function ReservationHistory({ reservationId }: { reservationId: number }) {
  const load = useCallback((page: number, signal: AbortSignal) => listReservationHistory(reservationId, page, signal), [reservationId])
  return <StatusHistory load={load} entry={(change) => <ReservationStatusBadge status={change.status} />} />
}

function ReservationCard({ reservation: r }: { reservation: Reservation }) {
  return (
    <article aria-labelledby="vehicle" className={CARD}>
      <ReservationSummary reservation={r} headingId="vehicle" />

      {r.status === 'CONFIRMED' ? (
        <PickupCountdown deadline={r.pickupDeadline} />
      ) : (
        <p className="mt-5 text-sm text-slate-600">{RESERVATION_OUTCOMES[r.status]}</p>
      )}

      <dl className="mt-6 grid gap-x-4 gap-y-3 border-t border-slate-200 pt-5 text-sm sm:grid-cols-2">
        <div>
          <dt className="text-xs text-slate-500">Reserved on</dt>
          <dd className="mt-1">{dateTime(r.createdAt)}</dd>
        </div>
        <div>
          <dt className="text-xs text-slate-500">Pickup deadline</dt>
          <dd className="mt-1">{dateTime(r.pickupDeadline)}</dd>
        </div>
      </dl>
    </article>
  )
}

function PickupCountdown({ deadline }: { deadline: string }) {
  const [now, setNow] = useState(Date.now)
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  const end = new Date(deadline)
  const left = Math.max(0, Math.ceil((end.getTime() - now) / 1000))
  const [h, m, s] = [Math.floor(left / 3600), Math.floor((left % 3600) / 60), left % 60]
  const pad = (n: number) => String(n).padStart(2, '0')

  return (
    <div className="mt-5 rounded-lg bg-green-50 px-4 py-3 text-sm text-green-900">
      <p>Collect by {time.format(end)} to keep this reservation.</p>
      <p role="timer" aria-label="Time left to collect" className="mt-1 text-lg font-semibold tabular-nums">
        {left === 0 ? 'Pickup time is over' : `${h ? `${h}:` : ''}${pad(m)}:${pad(s)} left`}
      </p>
    </div>
  )
}
