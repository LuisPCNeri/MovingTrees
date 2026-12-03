import { useEffect, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner } from '../../components/form'
import { VehicleForm } from '../../components/VehicleForm'
import { VehicleStatusBadge } from '../../components/VehicleStatusBadge'
import { getVehicle, updateVehicle, type FleetVehicle, type VehicleStatus } from '../../api/fleetVehicles'
import type { ApiError } from '../../api/users'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

export function VehiclePage({ id }: { id: string }) {
  const [vehicle, setVehicle] = useState<FleetVehicle | null>(null)
  const [error, setError] = useState<ApiError | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    getVehicle(id, ctrl.signal)
      .then(setVehicle)
      .catch((e: ApiError) => e.name !== 'AbortError' && setError(e))
    return () => ctrl.abort()
  }, [id])

  // 400 = id is not a number, 404 = missing, removed or from another municipality
  const notFound = error?.status === 404 || error?.status === 400
  // the backend refuses changes while a trip holds the vehicle
  const onTrip = vehicle?.status === 'RESERVED' || vehicle?.status === 'IN_USE'
  const title = vehicle?.uniqueSerial ?? (notFound ? 'Vehicle not found' : 'Vehicle')

  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicles">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-3xl font-bold tracking-tight">{title}</h1>
        {vehicle && <VehicleStatusBadge status={vehicle.status} />}
      </div>
      <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
        <a href="/fleet/vehicles" className="hover:text-brand hover:underline">
          Vehicles
        </a>
        <span aria-hidden> / </span>
        <span aria-current="page">{title}</span>
      </nav>

      {error ? (
        <p role="alert" className="mt-6 text-sm text-red-700">
          {notFound ? 'This vehicle does not exist or was removed.' : error.message}
        </p>
      ) : !vehicle ? (
        <p className="mt-6 text-sm text-slate-500">Loading…</p>
      ) : (
        <section aria-labelledby="details" className={CARD}>
          <h2 id="details" className="text-lg font-semibold">
            Vehicle details
          </h2>
          <dl className="mt-5 grid gap-x-4 gap-y-4 text-sm sm:grid-cols-2">
            {[
              ['Type', vehicle.type.name],
              ['Current hub', vehicle.hub.name],
              ['Maximum load', `${vehicle.type.maxLoad} kg`],
              ['Range', `${vehicle.type.autonomy} km`],
              ['Battery capacity', `${vehicle.type.batteryCapacity} Wh`],
            ].map(([term, value]) => (
              <div key={term}>
                <dt className="text-xs text-slate-500">{term}</dt>
                <dd className="mt-1 font-medium text-slate-900">{value}</dd>
              </div>
            ))}
          </dl>
        </section>
      )}

      {vehicle && (
        <>
          {onTrip && (
            <p role="status" className="mt-6 max-w-5xl rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
              This vehicle is reserved or in use, so it can't be edited until the trip ends.
            </p>
          )}
          {notice && <Banner tone="success">{notice}</Banner>}
          <VehicleForm
            vehicle={vehicle}
            locked={onTrip}
            onSave={async (fields) => {
              setNotice(null)
              setVehicle(await updateVehicle(vehicle.id, { ...fields, status: fields.status as VehicleStatus }))
              setNotice('Changes saved.')
            }}
          />
        </>
      )}
    </AdminLayout>
  )
}
