import { useEffect, useState } from 'react'
import { Field, Select } from './form'
import { Pager } from './Pager'
import { VehicleStatusBadge } from './VehicleStatusBadge'
import { listVehicles, VEHICLE_STATUS_LABELS, type FleetVehicle, type VehicleListQuery, type VehicleStatus } from '../api/fleetVehicles'
import { useHubs } from '../api/hubs'
import { useVehicleTypes } from '../api/useVehicleTypes'
import type { Page } from '../api/users'

const PAGE_SIZE = 20
const COLUMNS = ['Code', 'Type', 'Hub', 'Capacity', 'Status']
const CELL = 'px-5 py-3.5'
const STATUS_OPTIONS = Object.entries(VEHICLE_STATUS_LABELS)

/** Hub, type and status selects; any change goes back to the first page. */
export function VehicleFilters({ query, onChange }: { query: VehicleListQuery; onChange: (query: VehicleListQuery) => void }) {
  const hubs = useHubs()
  const types = useVehicleTypes()
  const filter = (change: Partial<VehicleListQuery>) => onChange({ ...query, ...change, page: 0 })
  return (
    <div className="mt-6 grid gap-4 sm:max-w-3xl sm:grid-cols-3">
      <Field label="Hub" error={hubs.error}>
        <Select options={hubs.options} value={query.hubId} onChange={(e) => filter({ hubId: e.target.value })}>
          <option value="">All hubs</option>
        </Select>
      </Field>
      <Field label="Type" error={types.error}>
        <Select options={types.options} value={query.typeId} onChange={(e) => filter({ typeId: e.target.value })}>
          <option value="">All types</option>
        </Select>
      </Field>
      <Field label="Status">
        <Select options={STATUS_OPTIONS} value={query.status} onChange={(e) => filter({ status: e.target.value as VehicleStatus | '' })}>
          <option value="">All statuses</option>
        </Select>
      </Field>
    </div>
  )
}

/** The vehicles matching `query`, one page at a time. */
export function VehicleTable({ title, query, onPage }: { title: string; query: VehicleListQuery; onPage: (page: number) => void }) {
  const [data, setData] = useState<Page<FleetVehicle> | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    listVehicles({ ...query, size: PAGE_SIZE }, ctrl.signal)
      .then((res) => {
        setData(res)
        setError(null)
      })
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [query])

  return (
    <section aria-labelledby="vehicles" className="mt-7 rounded-xl border border-slate-200 bg-white shadow-sm">
      <div className="flex items-center justify-between px-5 py-5">
        <h2 id="vehicles" className="text-lg font-semibold">
          {title}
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
                    <td className={CELL}>
                      <a href={`/fleet/vehicles/${v.id}`} className="font-semibold text-blue-700 hover:underline">
                        {v.uniqueSerial}
                      </a>
                    </td>
                    <td className={CELL}>{v.type.name}</td>
                    <td className={CELL}>{v.hub?.name ?? 'No hub'}</td>
                    <td className={CELL}>{v.type.maxLoad} kg</td>
                    <td className={CELL}>
                      <VehicleStatusBadge status={v.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager data={data} onPage={onPage} />
        </>
      )}
    </section>
  )
}
