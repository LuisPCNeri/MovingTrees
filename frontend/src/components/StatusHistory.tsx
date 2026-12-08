import { useEffect, useState } from 'react'
import { ArrowRight } from 'lucide-react'
import { Pager } from './Pager'
import { VehicleStatusBadge } from './VehicleStatusBadge'
import { listStatusHistory, type StatusChange } from '../api/fleetVehicles'
import type { Page } from '../api/users'
import { dateTime } from '../format'

/** A vehicle's status changes, oldest first, one page at a time. */
export function StatusHistory({ vehicleId }: { vehicleId: number }) {
  const [page, setPage] = useState(0)
  const [data, setData] = useState<Page<StatusChange> | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    listStatusHistory(vehicleId, page, ctrl.signal)
      .then((res) => {
        setData(res)
        setError(null)
      })
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [vehicleId, page])

  if (error)
    return (
      <p role="alert" className="mt-4 text-sm text-red-700">
        {error}
      </p>
    )
  if (!data) return <p className="mt-4 text-sm text-slate-500">Loading…</p>
  if (!data.content.length) return <p className="mt-4 text-sm text-slate-500">No status changes yet.</p>

  return (
    <>
      <ol className="mt-4 divide-y divide-slate-100">
        {data.content.map((change) => (
          <li key={change.id} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 py-3">
            <span className="flex flex-wrap items-center gap-2">
              {change.fromStatus && (
                <>
                  <VehicleStatusBadge status={change.fromStatus} />
                  <ArrowRight className="size-3.5 text-slate-400" aria-label="to" />
                </>
              )}
              <VehicleStatusBadge status={change.toStatus} />
              <span className="text-sm text-slate-700">{change.reason}</span>
            </span>
            <time dateTime={change.occurredAt} className="text-xs text-slate-500">
              {dateTime(change.occurredAt)}
            </time>
          </li>
        ))}
      </ol>
      {data.totalPages > 1 && <Pager data={data} onPage={setPage} />}
    </>
  )
}
