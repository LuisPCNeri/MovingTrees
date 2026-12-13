import { useCallback, useState, type ReactNode } from 'react'
import { ArrowRight } from 'lucide-react'
import { Pager } from './Pager'
import { useLoad } from './useLoad'
import { VehicleStatusBadge } from './VehicleStatusBadge'
import { listStatusHistory } from '../api/fleetVehicles'
import type { Page } from '../api/users'
import { dateTime } from '../format'

interface Props<T> {
  /** loads one page; give a stable function (useCallback) */
  load: (page: number, signal: AbortSignal) => Promise<Page<T>>
  /** what changed, shown before the time */
  entry: (change: T) => ReactNode
  /** the time shown for an entry; defaults to its occurredAt */
  at?: (change: T) => string
  empty?: string
}

/** Status changes, oldest first, one page at a time; also lists other dated records through `at`. */
export function StatusHistory<T extends { id: number }>({
  load,
  entry,
  at = (change) => (change as T & { occurredAt: string }).occurredAt,
  empty = 'No status changes yet.',
}: Props<T>) {
  const [page, setPage] = useState(0)
  const { data, error } = useLoad(useCallback((signal: AbortSignal) => load(page, signal), [load, page]))

  if (error)
    return (
      <p role="alert" className="mt-4 text-sm text-red-700">
        {error.message}
      </p>
    )
  if (!data) return <p className="mt-4 text-sm text-slate-500">Loading…</p>
  if (!data.content.length) return <p className="mt-4 text-sm text-slate-500">{empty}</p>

  return (
    <>
      <ol className="mt-4 divide-y divide-slate-100">
        {data.content.map((change) => (
          <li key={change.id} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
            <span className="flex flex-wrap items-center gap-2">{entry(change)}</span>
            <time dateTime={at(change)} className="text-xs text-slate-500">
              {dateTime(at(change))}
            </time>
          </li>
        ))}
      </ol>
      {data.totalPages > 1 && <Pager data={data} onPage={setPage} />}
    </>
  )
}

/** A vehicle's lifecycle: each change shows the status it left, the new one and why. */
export function VehicleStatusHistory({ vehicleId }: { vehicleId: number }) {
  const load = useCallback((page: number, signal: AbortSignal) => listStatusHistory(vehicleId, page, signal), [vehicleId])
  return (
    <StatusHistory
      load={load}
      entry={(change) => (
        <>
          {change.fromStatus && (
            <>
              <VehicleStatusBadge status={change.fromStatus} />
              <ArrowRight className="size-3.5 text-slate-400" aria-label="to" />
            </>
          )}
          <VehicleStatusBadge status={change.toStatus} />
          <span className="text-sm text-slate-700">{change.reason}</span>
        </>
      )}
    />
  )
}
