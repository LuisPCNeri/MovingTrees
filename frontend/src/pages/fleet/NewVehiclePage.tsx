import { AdminLayout } from '../../components/AdminLayout'
import { VehicleForm } from '../../components/VehicleForm'
import { createVehicle } from '../../api/fleetVehicles'

export function NewVehiclePage() {
  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicles">
      <h1 className="text-3xl font-bold tracking-tight">Register vehicle</h1>
      <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
        <a href="/fleet/vehicles" className="hover:text-brand hover:underline">
          Vehicles
        </a>
        <span aria-hidden> / </span>
        <span aria-current="page">New registration</span>
      </nav>

      <VehicleForm
        onSave={async (fields) => {
          await createVehicle(fields)
          location.assign('/fleet/vehicles')
        }}
      />
    </AdminLayout>
  )
}
