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
      <h2 id={headingId} className="mt-4 text-2xl leading-tight text-forest">
        {r.vehicleName} · {r.vehicleCode}
      </h2>
      <p className="mt-3 flex items-center gap-2 text-sm font-medium text-slate-500">
        <span className="grid size-6 place-items-center rounded-full bg-mint/45 text-forest" aria-hidden>
          <Clock className="size-3.5" />
        </span>
        {date.format(start)} · {time.format(start)} – {time.format(new Date(r.endAt))}
      </p>
      <p className="mt-2 flex items-center gap-2 text-sm font-medium text-slate-500">
        <span className="grid size-6 place-items-center rounded-full bg-mint/45 text-forest" aria-hidden>
          <MapPin className="size-3.5" />
        </span>
        {r.hubName}
      </p>
    </>
  )
}
