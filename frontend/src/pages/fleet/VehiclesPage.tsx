import { useEffect, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Pager } from '../../components/Pager'
import { VehicleStatusBadge } from '../../components/VehicleStatusBadge'
import { listVehicles, type FleetVehicle } from '../../api/fleetVehicles'
import type { Page } from '../../api/users'

const PAGE_SIZE = 20
const COLUMNS = ['Code', 'Type', 'Current hub', 'Capacity', 'Status']
const CELL = 'px-5 py-3.5'

export function VehiclesPage() {
  const [page, setPage] = useState(0)
  const [data, setData] = useState<Page<FleetVehicle> | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    listVehicles({ page, size: PAGE_SIZE }, ctrl.signal)
      .then((res) => {
        setData(res)
        setError(null)
      })
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [page])

  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicles">
      <h1 className="text-3xl font-bold tracking-tight">Vehicles</h1>
      <p className="mt-3 text-sm text-slate-600">Track where each municipal fleet vehicle is and whether it can be used.</p>

      <section aria-labelledby="vehicles" className="mt-7 rounded-xl border border-slate-200 bg-white shadow-sm">
        <div className="flex items-center justify-between px-5 py-5">
          <h2 id="vehicles" className="text-lg font-semibold">
            Registered vehicles
          </h2>
          {data && <span className="text-xs text-slate-500">{data.totalElements} records</span>}
        </div>

        {error ? (
          <p role="alert" className="px-5 pb-6 text-sm text-red-700">
            {error}
          </p>
        ) : !data ? (
          <p className="px-5 pb-6 text-sm text-slate-500">Loading…</p>
        ) : data.content.length === 0 ? (
          <p className="px-5 pb-6 text-sm text-slate-500">No vehicles found.</p>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    {COLUMNS.map((c) => (
                      <th key={c} className={`${CELL} font-medium`}>
                        {c}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody className="text-slate-700">
                  {data.content.map((v) => (
                    <tr key={v.id} className="even:bg-[#f7f9f6]">
                      <td className={`${CELL} font-medium text-slate-900`}>{v.uniqueSerial}</td>
                      <td className={CELL}>{v.type.name}</td>
                      <td className={CELL}>{v.hub.name}</td>
                      <td className={CELL}>{v.type.maxLoad} kg</td>
                      <td className={CELL}>
                        <VehicleStatusBadge status={v.status} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager data={data} onPage={setPage} />
          </>
        )}
      </section>
    </AdminLayout>
  )
}
