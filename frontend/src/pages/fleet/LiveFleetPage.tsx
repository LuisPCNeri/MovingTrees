import { useEffect, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { CELL, Table } from '../../components/Table'
import { VehicleLink } from '../../components/VehicleList'
import { VehicleStatusBadge } from '../../components/VehicleStatusBadge'
import { getLiveFleet, openLiveFleetStream, type LiveVehicle } from '../../api/liveFleet'
import { dateTime } from '../../format'

type Connection = 'connecting' | 'live' | 'reconnecting' | 'closed'

const CONNECTION: Record<Connection, [label: string, dot: string]> = {
  connecting: ['Connecting…', 'bg-slate-400'],
  live: ['Live', 'bg-green-600'],
  reconnecting: ['Reconnecting…', 'bg-amber-500'],
  closed: ['Live updates stopped. Reload the page to try again.', 'bg-red-600'],
}

// an update can arrive before the first list, so keep whichever copy of a vehicle is newer
const newer = (a: LiveVehicle | undefined, b: LiveVehicle) => (a && (a.lastSeenAt ?? '') > (b.lastSeenAt ?? '') ? a : b)
const bySerial = (vehicles: Map<number, LiveVehicle>) => [...vehicles.values()].sort((a, b) => a.uniqueSerial.localeCompare(b.uniqueSerial))

export function LiveFleetPage() {
  const [vehicles, setVehicles] = useState<Map<number, LiveVehicle> | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [connection, setConnection] = useState<Connection>('connecting')

  useEffect(() => {
    const merge = (incoming: LiveVehicle[]) =>
      setVehicles((current) => {
        const next = new Map(current)
        for (const v of incoming) next.set(v.id, newer(next.get(v.id), v))
        return next
      })

    const stream = openLiveFleetStream()
    stream.onopen = () => setConnection('live')
    // the browser retries by itself unless the server refused the stream
    stream.onerror = () => setConnection(stream.readyState === EventSource.CLOSED ? 'closed' : 'reconnecting')
    stream.addEventListener('vehicle-update', (e) => merge([JSON.parse((e as MessageEvent<string>).data)]))

    const ctrl = new AbortController()
    getLiveFleet(ctrl.signal)
      .then(merge)
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => {
      ctrl.abort()
      stream.close()
    }
  }, [])

  const [label, dot] = CONNECTION[connection]
  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Live fleet">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-bold tracking-tight">Live fleet</h1>
        <p role="status" className="flex items-center gap-2 text-sm text-slate-700">
          <span className={`size-2.5 rounded-full ${dot}`} aria-hidden />
          {label}
        </p>
      </div>
      <p className="mt-3 text-sm text-slate-600">Battery, position and lock state as the vehicles report them.</p>

      <section aria-label="Vehicles" className="mt-7 rounded-xl border border-slate-200 bg-white shadow-sm">
        {error ? (
          <p role="alert" className="px-5 py-6 text-sm text-red-700">
            {error}
          </p>
        ) : !vehicles ? (
          <p className="px-5 py-6 text-sm text-slate-500">Loading…</p>
        ) : vehicles.size === 0 ? (
          <p className="px-5 py-6 text-sm text-slate-500">No vehicles in this municipality yet.</p>
        ) : (
          <Table columns={['Vehicle', 'Status', 'Hub', 'Battery', 'Position', 'Lock', 'Last report']}>
            {bySerial(vehicles).map((v) => (
              <tr key={v.id}>
                <td className={CELL}>
                  <VehicleLink vehicle={v} />
                </td>
                <td className={CELL}>
                  <VehicleStatusBadge status={v.status} />
                </td>
                <td className={CELL}>{v.hub?.name ?? '—'}</td>
                <td className={`${CELL} tabular-nums`}>{v.batteryPercent === null ? '—' : `${Math.round(v.batteryPercent)}%`}</td>
                <td className={`${CELL} tabular-nums`}>
                  {v.latitude === null || v.longitude === null ? '—' : `${v.latitude.toFixed(5)}, ${v.longitude.toFixed(5)}`}
                </td>
                <td className={CELL}>{v.locked === null ? '—' : v.locked ? 'Locked' : 'Unlocked'}</td>
                <td className={CELL}>{v.lastSeenAt ? dateTime(v.lastSeenAt) : 'No reports yet'}</td>
              </tr>
            ))}
          </Table>
        )}
      </section>
    </AdminLayout>
  )
}
