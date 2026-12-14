import { useCallback } from 'react'
import { StatusHistory } from './StatusHistory'
import { faultName, listTickets, SEVERITY_LABELS, TICKET_STATUS_LABELS } from '../api/tickets'

/** The vehicle's maintenance tickets, each linking to its page, with when it was opened. */
export function VehicleTickets({ vehicleId }: { vehicleId: number }) {
  const load = useCallback(
    (page: number, signal: AbortSignal) => listTickets({ vehicleId, status: '', severity: '', overdue: '', page }, signal),
    [vehicleId],
  )
  return (
    <StatusHistory
      load={load}
      at={(t) => t.createdAt}
      empty="No maintenance tickets for this vehicle."
      entry={(t) => (
        <>
          <a href={`/maintenance/${t.id}`} className="font-semibold text-blue-700 hover:underline">
            #{t.id}
          </a>
          <span className="text-sm text-slate-900">{faultName(t.type)}</span>
          <span className="text-xs text-slate-600">
            {SEVERITY_LABELS[t.severity]} · {TICKET_STATUS_LABELS[t.status]}
          </span>
        </>
      )}
    />
  )
}
