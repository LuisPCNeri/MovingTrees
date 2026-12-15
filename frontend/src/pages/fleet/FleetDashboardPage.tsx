import { useEffect, useState } from 'react'
import { BatteryFull, Bike, ChartColumn } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { StatButton } from '../../components/StatButton'
import { VehicleFilters, VehicleTable } from '../../components/VehicleList'
import { ALL_VEHICLES, getFleetSummary, VEHICLE_STATUS_LABELS, type VehicleStatus } from '../../api/fleetVehicles'

const TODAY = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'short', year: 'numeric' }).format(new Date())

export function FleetDashboardPage() {
  const [query, setQuery] = useState(ALL_VEHICLES)
  const [counts, setCounts] = useState<Partial<Record<VehicleStatus, number>> | null>(null)
  const [failed, setFailed] = useState(false)

  // the counters follow the hub filter; the backend can't count by type
  useEffect(() => {
    const ctrl = new AbortController()
    getFleetSummary(query.hubId, ctrl.signal)
      .then((res) => {
        setCounts(Object.fromEntries(res.counts.map((c) => [c.status, c.count])))
        setFailed(false)
      })
      .catch((e: Error) => e.name !== 'AbortError' && setFailed(true))
    return () => ctrl.abort()
  }, [query.hubId])

  const total = counts ? Object.values(counts).reduce((sum, n) => sum + n, 0) : undefined
  const showStatus = (status: VehicleStatus | '') => setQuery({ ...query, status, page: 0 })

  return (
    <AdminLayout active="Overview" breadcrumb="Municipality / Overview">
      <h1 className="text-3xl font-bold tracking-tight">The city in motion</h1>
      <p className="mt-3 text-sm text-slate-600">{TODAY} · Monitor operations in real time.</p>

      <VehicleFilters query={query} onChange={setQuery} />

      {failed && (
        <p role="alert" className="mt-6 text-sm text-red-700">
          Could not load the fleet counts.
        </p>
      )}
      <div className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-3 sm:gap-4 xl:grid-cols-6">
        <StatButton label="Total fleet" value={total} icon={Bike} pressed={query.status === ''} onClick={() => showStatus('')} />
        {Object.entries(VEHICLE_STATUS_LABELS).map(([key, label]) => (
          <StatButton
            key={key}
            label={label}
            value={counts?.[key as VehicleStatus]}
            icon={key === 'AVAILABLE' ? BatteryFull : ChartColumn}
            pressed={query.status === key}
            onClick={() => showStatus(query.status === key ? '' : (key as VehicleStatus))}
          />
        ))}
      </div>
      {query.typeId && <p className="mt-3 text-xs text-slate-600">Counters include every vehicle type.</p>}

      <VehicleTable title="Fleet monitoring" query={query} onPage={(page) => setQuery({ ...query, page })} />
    </AdminLayout>
  )
}
