import { CalendarClock, Check } from 'lucide-react'
import type { Status } from '../api/users'

export function StatusBadge({ status }: { status: Status }) {
  const active = status === 'ACTIVE'
  const Icon = active ? Check : CalendarClock
  return (
    <span className={`chip ring-1 ${active ? 'bg-green-50 text-green-800 ring-green-200' : 'bg-amber-50 text-amber-800 ring-amber-200'}`}>
      <Icon className="size-3" aria-hidden />
      {active ? 'Active' : 'Inactive'}
    </span>
  )
}
