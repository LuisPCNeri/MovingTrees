import { useEffect, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Field, Select } from '../../components/form'
import { Pager } from '../../components/Pager'
import { VehicleStatusBadge } from '../../components/VehicleStatusBadge'
import { listVehicles, VEHICLE_STATUS_LABELS, type FleetVehicle, type VehicleStatus } from '../../api/fleetVehicles'
import { listVehicleTypes, type VehicleType } from '../../api/vehicleTypes'
import type { Page } from '../../api/users'

const PAGE_SIZE = 20
const COLUMNS = ['Code', 'Type', 'Current hub', 'Capacity', 'Status']
const CELL = 'px-5 py-3.5'
const STATUS_OPTIONS = Object.entries(VEHICLE_STATUS_LABELS)

interface Filters {
  status: VehicleStatus | ''
  typeId: string
}

export function VehiclesPage() {
  const [filters, setFilters] = useState<Filters>({ status: '', typeId: '' })
  const [page, setPage] = useState(0)
  const [types, setTypes] = useState<VehicleType[]>([])
  const [typesFailed, setTypesFailed] = useState(false)
  const [data, setData] = useState<Page<FleetVehicle> | null>(null)
  const [error, setError] = useState<string | null>(null)

  // any filter change goes back to the first page
  const updateFilters = (change: Partial<Filters>) => {
    setFilters({ ...filters, ...change })
    setPage(0)
  }

  useEffect(() => {
    const ctrl = new AbortController()
    listVehicleTypes(ctrl.signal)
      .then(setTypes)
      .catch((e: Error) => e.name !== 'AbortError' && setTypesFailed(true))
    return () => ctrl.abort()
  }, [])

  useEffect(() => {
    const ctrl = new AbortController()
    listVehicles({ ...filters, page, size: PAGE_SIZE }, ctrl.signal)
      .then((res) => {
        setData(res)
        setError(null)
      })
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [page, filters])

  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicles">
      <h1 className="text-3xl font-bold tracking-tight">Vehicles</h1>
      <p className="mt-3 text-sm text-slate-600">Track where each municipal fleet vehicle is and whether it can be used.</p>

      <div className="mt-6 grid gap-4 sm:max-w-xl sm:grid-cols-2">
        <Field label="Status">
          <Select options={STATUS_OPTIONS} value={filters.status} onChange={(e) => updateFilters({ status: e.target.value as VehicleStatus | '' })}>
            <option value="">All statuses</option>
          </Select>
        </Field>
        <Field label="Type" error={typesFailed ? 'Could not load vehicle types.' : undefined}>
          <Select
            options={types.map((t) => [String(t.id), t.name])}
            value={filters.typeId}
            onChange={(e) => updateFilters({ typeId: e.target.value })}
          >
            <option value="">All types</option>
          </Select>
        </Field>
      </div>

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
