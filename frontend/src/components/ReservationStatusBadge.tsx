import { Ban, CalendarX, Check, CircleCheck, Navigation, type LucideIcon } from 'lucide-react'
import type { ReservationStatus } from '../api/reservations'

const BADGES: Record<ReservationStatus, [string, LucideIcon, string]> = {
  CONFIRMED: ['Confirmed', Check, 'bg-green-50 text-green-800 ring-green-200'],
  IN_PROGRESS: ['In progress', Navigation, 'bg-sky-50 text-sky-800 ring-sky-200'],
  COMPLETED: ['Completed', CircleCheck, 'bg-slate-100 text-slate-700 ring-slate-200'],
  CANCELLED: ['Cancelled', Ban, 'bg-slate-100 text-slate-700 ring-slate-200'],
  EXPIRED: ['Expired', CalendarX, 'bg-red-50 text-red-800 ring-red-200'],
}

export function ReservationStatusBadge({ status }: { status: ReservationStatus }) {
  const [label, Icon, colours] = BADGES[status]
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs ring-1 ${colours}`}>
      <Icon className="size-3" aria-hidden />
      {label}
    </span>
  )
}
