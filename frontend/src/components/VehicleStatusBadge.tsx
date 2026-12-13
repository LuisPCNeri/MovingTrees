import { BatteryLow, CalendarDays, Check, Pause, Play, TriangleAlert, Wrench, type LucideIcon } from 'lucide-react'
import { VEHICLE_STATUS_LABELS, type UnavailableReason, type VehicleStatus } from '../api/fleetVehicles'

const BADGES: Record<VehicleStatus, [LucideIcon, string]> = {
  AVAILABLE: [Check, 'bg-green-50 text-green-800 ring-green-200'],
  RESERVED: [CalendarDays, 'bg-amber-50 text-amber-800 ring-amber-200'],
  IN_USE: [Play, 'bg-sky-50 text-sky-800 ring-sky-200'],
  MAINTENANCE: [Wrench, 'bg-orange-50 text-orange-800 ring-orange-200'],
  OUT_OF_SERVICE: [Pause, 'bg-slate-100 text-slate-700 ring-slate-200'],
}

const REASONS: Record<UnavailableReason, [LucideIcon, string]> = {
  INSUFFICIENT_BATTERY: [BatteryLow, 'Low battery'],
  ACTIVE_FAULT: [TriangleAlert, 'Fault'],
  OPEN_MAINTENANCE_TICKET: [Wrench, 'Open ticket'],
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

/** One red badge per reason the vehicle can't be booked right now. */
export function UnavailableBadges({ reasons }: { reasons: UnavailableReason[] }) {
  return reasons.map((reason) => {
    const [Icon, label] = REASONS[reason]
    return (
      <span
        key={reason}
        className="ml-1.5 inline-flex items-center gap-1.5 rounded-md bg-red-50 px-2 py-1 text-xs text-red-800 ring-1 ring-red-200"
      >
        <Icon className="size-3" aria-hidden />
        {label}
      </span>
    )
  })
}
