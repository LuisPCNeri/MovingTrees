import { Ban, CalendarX, Check, CircleCheck, Navigation, type LucideIcon } from 'lucide-react'
import { RESERVATION_LABELS, type ReservationStatus } from '../api/reservations'

const BADGES: Record<ReservationStatus, [LucideIcon, string]> = {
  CONFIRMED: [Check, 'bg-green-50 text-green-800 ring-green-200'],
  IN_PROGRESS: [Navigation, 'bg-sky-50 text-sky-800 ring-sky-200'],
  COMPLETED: [CircleCheck, 'bg-slate-100 text-slate-700 ring-slate-200'],
  CANCELLED: [Ban, 'bg-slate-100 text-slate-700 ring-slate-200'],
  EXPIRED: [CalendarX, 'bg-red-50 text-red-800 ring-red-200'],
}

export function ReservationStatusBadge({ status }: { status: ReservationStatus }) {
  const [Icon, colours] = BADGES[status]
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs ring-1 ${colours}`}>
      <Icon className="size-3" aria-hidden />
      {RESERVATION_LABELS[status]}
    </span>
  )
}
