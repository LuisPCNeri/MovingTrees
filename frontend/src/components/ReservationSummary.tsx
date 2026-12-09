import { Clock, MapPin } from 'lucide-react'
import { ReservationStatusBadge } from './ReservationStatusBadge'
import type { Reservation } from '../api/reservations'
import { date, time } from '../format'

/** Status, vehicle, period and hub at the top of a reservation card; `headingId` labels the card. */
export function ReservationSummary({ reservation: r, headingId }: { reservation: Reservation; headingId: string }) {
  const start = new Date(r.startAt)
  return (
    <>
      <ReservationStatusBadge status={r.status} />
      <h2 id={headingId} className="mt-4 text-xl font-semibold">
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
    </>
  )
}
