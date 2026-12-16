import { useEffect, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb, DetailList } from '../../components/Details'
import { Banner } from '../../components/form'
import { CELL, Table } from '../../components/Table'
import { TransferDialog } from '../../components/TransferDialog'
import { VehicleLink } from '../../components/VehicleList'
import { VehicleStatusBadge } from '../../components/VehicleStatusBadge'
import { getHub, type HubDetails } from '../../api/hubs'
import type { FleetVehicle } from '../../api/fleetVehicles'
import type { ApiError } from '../../api/users'

const COLUMNS = ['Code', 'Type', 'Status', 'Actions']
const CARD = 'mt-6 rounded-xl border border-slate-200 bg-white shadow-sm'

export function HubPage({ id }: { id: string }) {
  const [hub, setHub] = useState<HubDetails | null>(null)
  const [error, setError] = useState<ApiError | null>(null)
  const [moving, setMoving] = useState<FleetVehicle | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    getHub(id, ctrl.signal)
      .then(setHub)
      .catch((e: ApiError) => e.name !== 'AbortError' && setError(e))
    return () => ctrl.abort()
  }, [id])

  // 404 = missing or from another municipality
  const notFound = error?.status === 404
  const title = hub?.name ?? (notFound ? 'Hub not found' : 'Hub')

  function moved(vehicle: FleetVehicle) {
    setMoving(null)
    setNotice(`${vehicle.uniqueSerial} moved to ${vehicle.hub?.name}.`)
    // the vehicle left this hub, so it leaves the list and the count
    setHub((h) => h && { ...h, occupancy: h.occupancy - 1, vehicles: h.vehicles.filter((v) => v.id !== vehicle.id) })
  }

  return (
    <AdminLayout active="Hubs" breadcrumb="Municipality / Hubs">
      <h1 className="text-3xl font-bold tracking-tight">{title}</h1>
      <Breadcrumb href="/hubs" parent="Hubs" current={title} />

      {error ? (
        <p role="alert" className="mt-6 text-sm text-red-700">
          {notFound ? 'This hub does not exist.' : error.message}
        </p>
      ) : !hub ? (
        <p className="mt-6 text-sm text-slate-500">Loading…</p>
      ) : (
        <>
          <section aria-labelledby="details" className={`${CARD} max-w-2xl p-4 sm:p-6`}>
            <h2 id="details" className="text-lg font-semibold">
              Hub details
            </h2>
            <DetailList
              items={[
                ['Location', `${hub.latitude.toFixed(4)}, ${hub.longitude.toFixed(4)}`],
                ['Green space', hub.greenSpace ? 'Yes' : 'No'],
                ['Municipality', hub.municipality],
                ['Vehicles', String(hub.occupancy)],
              ]}
            />
          </section>

          {notice && <Banner tone="success">{notice}</Banner>}

          <section aria-labelledby="vehicles" className={CARD}>
            <div className="flex items-center justify-between px-5 py-5">
              <h2 id="vehicles" className="text-lg font-semibold">
                Vehicles at this hub
              </h2>
              <span className="text-xs text-slate-500">{hub.vehicles.length} records</span>
            </div>
            {hub.vehicles.length === 0 ? (
              <p className="px-5 pb-6 text-sm text-slate-500">No vehicles at this hub.</p>
            ) : (
              <Table columns={COLUMNS}>
                {hub.vehicles.map((v) => (
                  <tr key={v.id}>
                    <td className={CELL}>
                      <VehicleLink vehicle={v} />
                    </td>
                    <td className={CELL}>{v.type.name}</td>
                    <td className={CELL}>
                      <VehicleStatusBadge status={v.status} />
                    </td>
                    <td className={CELL}>
                      <button
                        type="button"
                        onClick={() => setMoving(v)}
                        aria-label={`Transfer ${v.uniqueSerial}`}
                        className="font-semibold text-blue-700 hover:underline"
                      >
                        Transfer
                      </button>
                    </td>
                  </tr>
                ))}
              </Table>
            )}
          </section>
        </>
      )}

      {moving && hub && <TransferDialog vehicle={moving} fromHubId={hub.id} onDone={moved} onClose={() => setMoving(null)} />}
    </AdminLayout>
  )
}
