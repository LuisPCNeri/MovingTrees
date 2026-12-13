import { useCallback } from 'react'
import { Field, Select } from './form'
import { CELL } from './Table'
import { TableCard } from './TableCard'
import { UnavailableBadges, VehicleStatusBadge } from './VehicleStatusBadge'
import { listVehicles, VEHICLE_STATUS_LABELS, type FleetVehicle, type VehicleListQuery, type VehicleStatus } from '../api/fleetVehicles'
import { useHubs } from '../api/hubs'
import { useVehicleTypes } from '../api/useVehicleTypes'

const PAGE_SIZE = 20
const COLUMNS = ['Code', 'Type', 'Hub', 'Capacity', 'Status']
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

/** The vehicle's serial, linking to its page. */
export function VehicleLink({ vehicle }: { vehicle: Pick<FleetVehicle, 'id' | 'uniqueSerial'> }) {
  return (
    <a href={`/fleet/vehicles/${vehicle.id}`} className="font-semibold text-blue-700 hover:underline">
      {vehicle.uniqueSerial}
    </a>
  )
}

/** The vehicles matching `query`, one page at a time. */
export function VehicleTable({ title, query, onPage }: { title: string; query: VehicleListQuery; onPage: (page: number) => void }) {
  const load = useCallback((signal: AbortSignal) => listVehicles({ ...query, size: PAGE_SIZE }, signal), [query])
  return (
    <TableCard
      title={title}
      columns={COLUMNS}
      load={load}
      empty="No vehicles found."
      onPage={onPage}
      row={(v) => (
        <tr key={v.id}>
          <td className={CELL}>
            <VehicleLink vehicle={v} />
          </td>
          <td className={CELL}>{v.type.name}</td>
          <td className={CELL}>{v.hub?.name ?? 'No hub'}</td>
          <td className={CELL}>{v.type.maxLoad} kg</td>
          <td className={CELL}>
            <VehicleStatusBadge status={v.status} />
            <UnavailableBadges reasons={v.unavailableReasons} />
          </td>
        </tr>
      )}
    />
  )
}
