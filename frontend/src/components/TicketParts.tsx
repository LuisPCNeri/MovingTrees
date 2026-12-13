import { useState } from 'react'
import { dateTime } from '../format'
import type { Intervention } from '../api/tickets'

const INTERVENTIONS = { INSPECTION: 'Inspection', REPAIR: 'Repair', BATTERY_REPLACEMENT: 'Battery replacement' }

/** GET /tickets/{id}/photo; the ticket does not say whether a photo was attached, so a failed load (404) shows the placeholder. */
export function TicketPhoto({ ticketId, vehicleSerial }: { ticketId: number; vehicleSerial: string }) {
  const [noPhoto, setNoPhoto] = useState(false)
  return noPhoto ? (
    <p className="mt-4 rounded-lg border border-dashed border-slate-300 p-6 text-center text-sm text-slate-500">No photo attached.</p>
  ) : (
    <img
      src={`/api/tickets/${ticketId}/photo`}
      alt={`Photo reported for ${vehicleSerial}`}
      onError={() => setNoPhoto(true)}
      className="mt-4 max-h-96 w-full rounded-lg border border-slate-200 object-contain"
    />
  )
}

/** Work recorded on a ticket, oldest first. */
export function InterventionList({ interventions }: { interventions: Intervention[] }) {
  return (
    <ul className="mt-4 space-y-3 text-sm">
      {interventions.map((i) => (
        <li key={i.id}>
          <p className="font-medium text-slate-900">
            {INTERVENTIONS[i.type]}
            {i.notes && `: ${i.notes}`}
          </p>
          <p className="text-xs text-slate-500">
            {dateTime(i.performedAt)} · {i.performedByName}
          </p>
        </li>
      ))}
    </ul>
  )
}
