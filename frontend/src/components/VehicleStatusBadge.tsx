import { CalendarDays, Check, Pause, Play, Wrench, type LucideIcon } from 'lucide-react'
import { VEHICLE_STATUS_LABELS, type VehicleStatus } from '../api/fleetVehicles'

const BADGES: Record<VehicleStatus, [LucideIcon, string]> = {
  AVAILABLE: [Check, 'bg-green-50 text-green-800 ring-green-200'],
  RESERVED: [CalendarDays, 'bg-amber-50 text-amber-800 ring-amber-200'],
  IN_USE: [Play, 'bg-sky-50 text-sky-800 ring-sky-200'],
  MAINTENANCE: [Wrench, 'bg-orange-50 text-orange-800 ring-orange-200'],
  OUT_OF_SERVICE: [Pause, 'bg-slate-100 text-slate-700 ring-slate-200'],
}

export function VehicleStatusBadge({ status }: { status: VehicleStatus }) {
  const [Icon, colours] = BADGES[status]
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs ring-1 ${colours}`}>
      <Icon className="size-3" aria-hidden />
      {VEHICLE_STATUS_LABELS[status]}
    </span>
  )
}
