import { useCallback } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Breadcrumb, DetailList } from '../../components/Details'
import { useLoad } from '../../components/useLoad'
import { ReserveLink, VehicleCard } from '../../components/VehicleCard'
import { listHubVehicles, toVehicle } from '../../api/vehicles'

const NOTE = 'mt-6 max-w-xl rounded-xl border border-slate-200 bg-white p-4 text-sm text-slate-600 shadow-sm'

/**
 * A vehicle as a field worker sees it. GET /vehicles/{id} is for fleet operators only, so the vehicle comes from its
 * hub's bookable list (GET /hubs/{hub}/vehicles): a vehicle missing there cannot be booked and gets no reserve button.
 */
export function WorkerVehiclePage({ id, hubId }: { id: string; hubId: string | null }) {
  return (
    <FieldWorkerLayout active="Vehicles" breadcrumb="Field worker / Vehicles">
      <h1 className="text-3xl font-bold tracking-tight">Vehicle</h1>
      <Breadcrumb href="/vehicles" parent="Vehicles" current={`#${id}`} />
      {hubId ? (
        <Details id={id} hubId={hubId} />
      ) : (
        <p className={NOTE}>
          Open this vehicle from the{' '}
          <a href="/vehicles" className="font-semibold text-brand hover:underline">
            vehicle list
          </a>
          .
        </p>
      )}
    </FieldWorkerLayout>
  )
}

function Details({ id, hubId }: { id: string; hubId: string }) {
  const { data, error } = useLoad(
    useCallback((signal: AbortSignal) => listHubVehicles({ hubId, typeId: '', minLoad: '', minAutonomy: '' }, signal), [hubId]),
  )
  const v = data?.find((b) => String(b.id) === id)

  if (!data)
    return (
      <p role={error ? 'alert' : 'status'} className={NOTE}>
        {error?.message ?? 'Loading…'}
      </p>
    )
  if (!v)
    return (
      <p role="status" className={NOTE}>
        This vehicle can't be booked right now. It may be in maintenance, low on battery or at another hub.
      </p>
    )
  return (
    <div className="mt-6 max-w-xl">
      <VehicleCard vehicle={toVehicle(v)}>
        <DetailList
          items={[
            ['Type', v.type.name],
            ['Hub', v.hub.name],
            ['Battery', v.batteryPercent === null ? 'Unknown' : `${Math.round(v.batteryPercent)}%`],
            ['Battery capacity', `${v.type.batteryCapacity} Wh`],
            ['Maximum load', `${v.type.maxLoad} kg`],
            ['Range', `${v.type.autonomy} km`],
          ]}
        />
        <ReserveLink vehicleId={v.id}>Reserve {v.uniqueSerial}</ReserveLink>
      </VehicleCard>
    </div>
  )
}
