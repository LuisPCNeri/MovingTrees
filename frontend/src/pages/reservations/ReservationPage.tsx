import { useEffect, useState } from 'react'
import { Clock, MapPin } from 'lucide-react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { ReservationStatusBadge } from '../../components/ReservationStatusBadge'
import type { Reservation, ReservationStatus } from '../../api/reservations'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' })
const dateTime = (iso: string) => `${date.format(new Date(iso))} · ${time.format(new Date(iso))}`

const SUMMARY: Partial<Record<ReservationStatus, string>> = {
  IN_PROGRESS: 'The vehicle was collected and the trip is under way.',
  COMPLETED: 'The trip ended and the vehicle was returned.',
  CANCELLED: 'This reservation was cancelled.',
  EXPIRED: 'Reservation released because it was not collected.',
}

// TODO: load the reservation with GET /reservations/{id} once the backend has it
export function ReservationPage({ id, reservation }: { id: string; reservation?: Reservation }) {
  return (
    <FieldWorkerLayout active="My reservations" breadcrumb="Field worker / My reservations">
      <h1 className="text-3xl font-bold tracking-tight">Reservation</h1>
      <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
        My reservations <span aria-hidden>/</span> <span aria-current="page">{reservation?.vehicleCode ?? id}</span>
      </nav>

      {reservation ? (
        <ReservationCard reservation={reservation} />
      ) : (
        <p role="status" className={`${CARD} text-sm text-slate-600`}>
          Reservation details are not available yet.
        </p>
      )}
    </FieldWorkerLayout>
  )
}

function ReservationCard({ reservation: r }: { reservation: Reservation }) {
  const start = new Date(r.startAt)
  return (
    <article aria-labelledby="vehicle" className={CARD}>
      <ReservationStatusBadge status={r.status} />
      <h2 id="vehicle" className="mt-4 text-xl font-semibold">
        {r.vehicleName} · {r.vehicleCode}
      </h2>
      <p className="mt-3 flex items-center gap-2 text-sm text-slate-700">
        <Clock className="size-4 text-slate-500" aria-hidden />
        {date.format(start)} · {time.format(start)} – {time.format(new Date(r.endAt))}
      </p>
      <p className="mt-2 flex items-center gap-2 text-sm text-slate-700">
        <MapPin className="size-4 text-slate-500" aria-hidden />
        {r.hubName}
      </p>

      {r.status === 'CONFIRMED' ? (
        <PickupCountdown deadline={r.pickupDeadline} />
      ) : (
        <p className="mt-5 text-sm text-slate-600">{SUMMARY[r.status]}</p>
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
