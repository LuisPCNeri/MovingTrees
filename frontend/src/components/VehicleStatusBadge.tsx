import { CalendarDays, Check, Pause, Play, Wrench, type LucideIcon } from 'lucide-react'
import type { VehicleStatus } from '../api/fleetVehicles'

const BADGES: Record<VehicleStatus, [string, LucideIcon, string]> = {
  AVAILABLE: ['Available', Check, 'bg-green-50 text-green-800 ring-green-200'],
  RESERVED: ['Reserved', CalendarDays, 'bg-amber-50 text-amber-800 ring-amber-200'],
  IN_USE: ['In use', Play, 'bg-sky-50 text-sky-800 ring-sky-200'],
  MAINTENANCE: ['Maintenance', Wrench, 'bg-orange-50 text-orange-800 ring-orange-200'],
  OUT_OF_SERVICE: ['Out of service', Pause, 'bg-slate-100 text-slate-700 ring-slate-200'],
}

export function VehicleStatusBadge({ status }: { status: VehicleStatus }) {
  const [label, Icon, colours] = BADGES[status]
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs ring-1 ${colours}`}>
      <Icon className="size-3" aria-hidden />
      {label}
    </span>
  )
}
