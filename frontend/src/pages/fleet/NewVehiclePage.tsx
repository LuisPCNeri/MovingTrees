import { AdminLayout } from '../../components/AdminLayout'
import { VehicleForm, type Hub } from '../../components/VehicleForm'
import { createVehicle } from '../../api/fleetVehicles'

// TODO: load the hubs from GET /hubs once the backend has it
export function NewVehiclePage({ hubs }: { hubs?: Hub[] }) {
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
        hubs={hubs}
        onSave={async (fields) => {
          await createVehicle(fields)
          location.assign('/fleet/vehicles')
        }}
      />
    </AdminLayout>
  )
}
