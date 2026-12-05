import { useEffect, useState } from 'react'
import { TriangleAlert } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { dateTime } from '../../format'
import { getHubsOverview, occupancyState, type HubOverview } from '../../api/hubs'

const STATES = {
  below: ['Below range', 'bg-amber-50 text-amber-800 ring-amber-200'],
  within: ['Within range', 'bg-green-50 text-green-800 ring-green-200'],
  above: ['Above range', 'bg-red-50 text-red-800 ring-red-200'],
} as const
const BADGE = 'inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs ring-1'

function range({ minOccupancy: min, maxOccupancy: max }: HubOverview) {
  if (min !== null && max !== null) return `${min}–${max} vehicles`
  if (min !== null) return `At least ${min} vehicles`
  if (max !== null) return `Up to ${max} vehicles`
  return null
}

function HubCard({ hub }: { hub: HubOverview }) {
  const target = range(hub)
  const [label, colours] = STATES[occupancyState(hub)]
  const alert = hub.activeAlert
  return (
    <li className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <h2 className="text-base font-semibold">
        <a href={`/hubs/${hub.id}`} className="text-blue-700 hover:underline">
          {hub.name}
        </a>
      </h2>
      <p className="mt-4 flex items-baseline gap-2">
        <span className="text-3xl font-bold tracking-tight">{hub.occupancy}</span>
        <span className="text-sm text-slate-600">vehicles</span>
      </p>
      <p className="mt-1 text-sm text-slate-600">{target ? `Range: ${target}` : 'No range set'}</p>
      <div className="mt-4 flex flex-wrap gap-2">
        {/* without limits there is no range to be in or out of */}
        {target && <span className={`${BADGE} ${colours}`}>{label}</span>}
        {alert && (
          <span className={`${BADGE} bg-red-50 text-red-800 ring-red-200`}>
            <TriangleAlert className="size-3" aria-hidden />
            {alert.limitType === 'MINIMUM' ? 'Too few vehicles' : 'Too many vehicles'} since {dateTime(alert.raisedAt)}
          </span>
        )}
      </div>
    </li>
  )
}

export function HubsOverviewPage() {
  const [hubs, setHubs] = useState<HubOverview[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    getHubsOverview(ctrl.signal)
      .then(setHubs)
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [])

  const alerts = hubs?.filter((h) => h.activeAlert).length

  return (
    <AdminLayout active="Hubs" breadcrumb="Municipality / Hubs / Overview">
      <h1 className="text-3xl font-bold tracking-tight">Hub occupancy</h1>
      <p className="mt-3 text-sm text-slate-600">
        How many vehicles each hub has against its target range.
        {alerts ? ` ${alerts} ${alerts === 1 ? 'hub needs' : 'hubs need'} attention.` : ''}
      </p>

      {error ? (
        <p role="alert" className="mt-6 text-sm text-red-700">
          {error}
        </p>
      ) : !hubs ? (
        <p className="mt-6 text-sm text-slate-500">Loading…</p>
      ) : hubs.length === 0 ? (
        <p className="mt-6 text-sm text-slate-500">No hubs yet.</p>
      ) : (
        <ul aria-label="Hubs" className="mt-7 grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {hubs.map((h) => (
            <HubCard key={h.id} hub={h} />
          ))}
        </ul>
      )}
    </AdminLayout>
  )
}
