import { useCallback, useState } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Banner, Field, Select, UnitField } from '../../components/form'
import { useLoad } from '../../components/useLoad'
import { ReserveLink, VehicleCard } from '../../components/VehicleCard'
import { useHubs } from '../../api/hubs'
import { useVehicleTypes } from '../../api/useVehicleTypes'
import { listHubVehicles, toVehicle, type HubVehiclesQuery } from '../../api/vehicles'

type Filter = 'minLoad' | 'minAutonomy'

// the backend takes whole, non-negative numbers; anything else stays on screen with a hint and is not sent
const invalid = (value: string) => value !== '' && !/^\d+$/.test(value)

export function BrowseVehiclesPage() {
  const hubs = useHubs()
  const types = useVehicleTypes()
  const [query, setQuery] = useState<Omit<HubVehiclesQuery, 'hubId'> & { hubId: string | null }>({
    hubId: null,
    typeId: '',
    minLoad: '',
    minAutonomy: '',
  })
  // until a hub is picked, show the first one
  const hubId = query.hubId ?? hubs.options[0]?.[0] ?? ''
  const change = (field: keyof HubVehiclesQuery) => (e: { target: { value: string } }) => setQuery({ ...query, [field]: e.target.value })
  const hint = (field: Filter) => (invalid(query[field]) ? 'Enter a whole number, 0 or more.' : undefined)

  return (
    <FieldWorkerLayout active="Vehicles" breadcrumb="Field worker / Vehicles">
      <h1 className="text-3xl font-bold tracking-tight">Vehicles</h1>
      <p className="mt-3 text-sm text-slate-600">Find a vehicle you can book now at a hub.</p>

      <div className="mt-6 grid max-w-5xl items-start gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Field label="Hub" error={hubs.error}>
          <Select options={hubs.options} value={hubId} onChange={change('hubId')} />
        </Field>
        <Field label="Type" error={types.error}>
          <Select options={types.options} value={query.typeId} onChange={change('typeId')}>
            <option value="">All types</option>
          </Select>
        </Field>
        <UnitField label="Minimum load" unit="kg" step="1" value={query.minLoad} onChange={change('minLoad')} error={hint('minLoad')} />
        <UnitField
          label="Minimum range"
          unit="km"
          step="1"
          value={query.minAutonomy}
          onChange={change('minAutonomy')}
          error={hint('minAutonomy')}
        />
      </div>

      {hubs.list?.length === 0 ? (
        <p className="mt-8 text-sm text-slate-500">There are no hubs in your municipality yet.</p>
      ) : (
        hubId && !invalid(query.minLoad) && !invalid(query.minAutonomy) && <Results query={{ ...query, hubId }} />
      )}
    </FieldWorkerLayout>
  )
}

function Results({ query }: { query: HubVehiclesQuery }) {
  const { hubId, typeId, minLoad, minAutonomy } = query
  const { data, error } = useLoad(
    useCallback(
      (signal: AbortSignal) => listHubVehicles({ hubId, typeId, minLoad, minAutonomy }, signal),
      [hubId, typeId, minLoad, minAutonomy],
    ),
  )

  if (error) return <Banner tone="error">{error.message}</Banner>
  if (!data) return <p className="mt-8 text-sm text-slate-500">Loading…</p>
  if (!data.length) return <p className="mt-8 text-sm text-slate-500">No vehicles available at this hub match these filters.</p>
  return (
    <section aria-labelledby="results" className="mt-8 max-w-5xl">
      <h2 id="results" className="text-lg font-semibold">
        {data.length === 1 ? '1 vehicle available' : `${data.length} vehicles available`}
      </h2>
      <ul className="mt-4 grid gap-4 md:grid-cols-2">
        {data.map((v) => (
          <li key={v.id}>
            <VehicleCard vehicle={toVehicle(v)}>
              <a
                href={`/vehicles/${v.id}?hub=${v.hub.id}`}
                className="mt-5 mr-6 inline-flex text-sm font-semibold text-slate-700 hover:underline"
              >
                Details of {v.uniqueSerial}
              </a>
              <ReserveLink vehicleId={v.id}>Reserve {v.uniqueSerial}</ReserveLink>
            </VehicleCard>
          </li>
        ))}
      </ul>
    </section>
  )
}
