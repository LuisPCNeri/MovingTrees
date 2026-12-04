import { useState } from 'react'
import { Plus } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { BUTTON_PRIMARY } from '../../components/styles'
import { VehicleFilters, VehicleTable } from '../../components/VehicleList'
import { ALL_VEHICLES } from '../../api/fleetVehicles'

export function VehiclesPage() {
  const [query, setQuery] = useState(ALL_VEHICLES)

  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicles">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">Vehicles</h1>
          <p className="mt-3 text-sm text-slate-600">Track where each municipal fleet vehicle is and whether it can be used.</p>
        </div>
        <a href="/fleet/vehicles/new" className={BUTTON_PRIMARY}>
          <Plus className="size-4" aria-hidden />
          New vehicle
        </a>
      </div>

      <VehicleFilters query={query} onChange={setQuery} />
      <VehicleTable title="Registered vehicles" query={query} onPage={(page) => setQuery({ ...query, page })} />
    </AdminLayout>
  )
}
