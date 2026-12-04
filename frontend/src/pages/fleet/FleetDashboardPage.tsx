import { useEffect, useState } from 'react'
import { BatteryFull, Bike, ChartColumn } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { StatButton } from '../../components/StatButton'
import { getFleetSummary, VEHICLE_STATUS_LABELS, type VehicleStatus } from '../../api/fleetVehicles'

const TODAY = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'short', year: 'numeric' }).format(new Date())

export function FleetDashboardPage() {
  const [counts, setCounts] = useState<Partial<Record<VehicleStatus, number>> | null>(null)
  const [failed, setFailed] = useState(false)
  const [status, setStatus] = useState<VehicleStatus | ''>('')

  useEffect(() => {
    const ctrl = new AbortController()
    getFleetSummary(ctrl.signal)
      .then((res) => setCounts(Object.fromEntries(res.counts.map((c) => [c.status, c.count]))))
      .catch((e: Error) => e.name !== 'AbortError' && setFailed(true))
    return () => ctrl.abort()
  }, [])

  const total = counts ? Object.values(counts).reduce((sum, n) => sum + n, 0) : undefined

  return (
    <AdminLayout active="Overview" breadcrumb="Municipality / Overview">
      <h1 className="text-3xl font-bold tracking-tight">The city in motion</h1>
      <p className="mt-3 text-sm text-slate-600">{TODAY} · Monitor operations in real time.</p>

      {failed && (
        <p role="alert" className="mt-6 text-sm text-red-700">
          Could not load the fleet counts.
        </p>
      )}

      <div className="mt-6 grid gap-4 sm:grid-cols-3 xl:grid-cols-6">
        <StatButton label="Total fleet" value={total} icon={Bike} pressed={status === ''} onClick={() => setStatus('')} />
        {Object.entries(VEHICLE_STATUS_LABELS).map(([key, label]) => (
          <StatButton
            key={key}
            label={label}
            value={counts?.[key as VehicleStatus]}
            icon={key === 'AVAILABLE' ? BatteryFull : ChartColumn}
            pressed={status === key}
            onClick={() => setStatus(status === key ? '' : (key as VehicleStatus))}
          />
        ))}
      </div>
    </AdminLayout>
  )
}
