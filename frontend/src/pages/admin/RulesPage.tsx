import { useCallback, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner, UnitField } from '../../components/form'
import { BUTTON_PRIMARY } from '../../components/styles'
import { useFormErrors } from '../../components/useFormErrors'
import { useLoad } from '../../components/useLoad'
import { dateTime } from '../../format'
import { useTeams } from '../../api/useTeams'
import { useVehicleTypes } from '../../api/useVehicleTypes'
import { getRules, saveRules, type MunicipalRules, type RulesInput } from '../../api/rules'

type Key = Exclude<keyof RulesInput, 'restrictedVehicleTypes'>
const CARD = 'mt-6 max-w-4xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const GRID = 'mt-4 grid gap-x-4 gap-y-5 sm:grid-cols-3'

const text = (data: FormData, key: Key) => String(data.get(key) ?? '').trim()

/** Mirrors the backend's checks so mistakes show on the field before saving. */
function validate(data: FormData) {
  const errors: Partial<Record<Key, string>> = {}
  const whole = (key: Key, min: number, max = Infinity, optional = false) => {
    const value = text(data, key)
    if (optional && value === '') return
    if (!/^\d+$/.test(value) || Number(value) < min || Number(value) > max)
      errors[key] = max === Infinity ? `Enter a whole number, ${min} or more.` : `Enter a whole number from ${min} to ${max}.`
  }
  whole('maxTripDurationMinutes', 1)
  whole('pickupWindowMinutes', 1)
  whole('minimumBatteryPercent', 0, 100)
  whole('availabilityTargetPercent', 0, 100)
  whole('hubMinimumOccupancy', 0, Infinity, true)
  whole('hubMaximumOccupancy', 0, Infinity, true)
  for (const key of ['depositAmount', 'overtimeRatePerMinute'] as const)
    if (!/^\d+(\.\d{1,2})?$/.test(text(data, key))) errors[key] = 'Enter an amount in euros, 0 or more, with up to 2 decimals.'
  const [min, max] = [text(data, 'hubMinimumOccupancy'), text(data, 'hubMaximumOccupancy')]
  if (!errors.hubMinimumOccupancy && !errors.hubMaximumOccupancy && min && max && Number(min) > Number(max))
    errors.hubMinimumOccupancy = 'Cannot be above the maximum.'
  return errors
}

function toInput(data: FormData): RulesInput {
  const optional = (key: Key) => (text(data, key) === '' ? null : Number(text(data, key)))
  // each ticked box is "teamId:typeId"
  const restricted = new Map<number, number[]>()
  for (const pair of data.getAll('restricted')) {
    const [teamId, typeId] = String(pair).split(':').map(Number)
    restricted.set(teamId, [...(restricted.get(teamId) ?? []), typeId])
  }
  return {
    maxTripDurationMinutes: Number(text(data, 'maxTripDurationMinutes')),
    minimumBatteryPercent: Number(text(data, 'minimumBatteryPercent')),
    pickupWindowMinutes: Number(text(data, 'pickupWindowMinutes')),
    hubMinimumOccupancy: optional('hubMinimumOccupancy'),
    hubMaximumOccupancy: optional('hubMaximumOccupancy'),
    depositAmount: Number(text(data, 'depositAmount')),
    overtimeRatePerMinute: Number(text(data, 'overtimeRatePerMinute')),
    availabilityTargetPercent: Number(text(data, 'availabilityTargetPercent')),
    restrictedVehicleTypes: [...restricted].map(([teamId, vehicleTypeIds]) => ({ teamId, vehicleTypeIds })),
  }
}

export function RulesPage() {
  const { data, setData, error } = useLoad(useCallback((signal: AbortSignal) => getRules(signal), []))
  const [saved, setSaved] = useState(false)

  return (
    <AdminLayout active="Rules and rates" breadcrumb="Municipality / Rules and rates">
      <h1 className="text-3xl font-bold tracking-tight">Rules and rates</h1>
      <p className="mt-3 text-sm text-slate-600">
        Saving creates a new version that applies to reservations made from then on.
        {data && ` Version ${data.version} is in force since ${dateTime(data.effectiveAt)}.`}{' '}
        <a href="/admin/rules/history" className="font-semibold text-brand hover:underline">
          See all versions
        </a>
      </p>
      {saved && data && <Banner tone="success">Rules saved. Version {data.version} is now in force.</Banner>}
      {data ? (
        // a new key after saving refills the form from the saved version
        <RulesForm
          key={data.version}
          rules={data}
          onSaved={(next) => {
            setData(next)
            setSaved(true)
          }}
          onEdit={() => setSaved(false)}
        />
      ) : (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {error?.message ?? 'Loading…'}
        </p>
      )}
    </AdminLayout>
  )
}

function RulesForm({ rules, onSaved, onEdit }: { rules: MunicipalRules; onSaved: (rules: MunicipalRules) => void; onEdit: () => void }) {
  const teams = useTeams()
  const types = useVehicleTypes()
  const { errors, error, saving, onSubmit, clearError } = useFormErrors<Key>(validate, ['maxTripDurationMinutes', ''])
  const field = (key: Key, label: string, unit: string, step = '1') => (
    <UnitField name={key} label={label} unit={unit} step={step} defaultValue={rules[key] ?? ''} error={errors[key]} />
  )
  const isRestricted = (teamId: number, typeId: number) =>
    rules.restrictedVehicleTypes.some((r) => r.teamId === teamId && r.vehicleTypeIds.includes(typeId))

  return (
    <form
      noValidate
      aria-label="Municipal rules"
      onSubmit={onSubmit(async (data) => onSaved(await saveRules(toInput(data))))}
      onChange={(e) => {
        clearError(e)
        onEdit()
      }}
    >
      <section aria-labelledby="reservations" className={CARD}>
        <h2 id="reservations" className="text-lg font-semibold">
          Reservations and trips
        </h2>
        <div className={GRID}>
          {field('maxTripDurationMinutes', 'Maximum trip duration', 'min')}
          {field('pickupWindowMinutes', 'Pickup window', 'min')}
          {field('minimumBatteryPercent', 'Minimum battery to reserve', '%')}
        </div>
      </section>

      <section aria-labelledby="hubs" className={CARD}>
        <h2 id="hubs" className="text-lg font-semibold">
          Hubs
        </h2>
        <p className="mt-1 text-sm text-slate-600">Leave a hub limit empty for no limit.</p>
        <div className={GRID}>
          {field('hubMinimumOccupancy', 'Minimum vehicles per hub', 'veh.')}
          {field('hubMaximumOccupancy', 'Maximum vehicles per hub', 'veh.')}
          {field('availabilityTargetPercent', 'Availability target', '%')}
        </div>
      </section>

      <section aria-labelledby="payments" className={CARD}>
        <h2 id="payments" className="text-lg font-semibold">
          Payments
        </h2>
        <div className={GRID}>
          {field('depositAmount', 'Deposit', '€', '0.01')}
          {field('overtimeRatePerMinute', 'Overtime rate per minute', '€', '0.01')}
        </div>
      </section>

      <section aria-labelledby="restrictions" className={CARD}>
        <h2 id="restrictions" className="text-lg font-semibold">
          Vehicle types by team
        </h2>
        <p className="mt-1 text-sm text-slate-600">Tick a box to stop that team from seeing and reserving that vehicle type.</p>
        {teams.error || types.error ? (
          <p role="alert" className="mt-4 text-sm text-red-700">
            {teams.error ?? types.error}
          </p>
        ) : !teams.list || !types.list ? (
          <p className="mt-4 text-sm text-slate-500">Loading…</p>
        ) : teams.list.length === 0 || types.list.length === 0 ? (
          <p className="mt-4 text-sm text-slate-500">Restrictions need at least one team and one vehicle type.</p>
        ) : (
          <div className="mt-4 overflow-x-auto">
            <table className="w-full text-left text-sm">
              <caption className="sr-only">Restricted vehicle types per team</caption>
              <thead>
                <tr className="border-b border-slate-200 text-xs text-slate-500">
                  <th scope="col" className="py-2 pr-4 font-medium">
                    Team
                  </th>
                  {types.list.map((type) => (
                    <th key={type.id} scope="col" className="px-3 py-2 text-center font-medium">
                      {type.name}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {teams.list.map((team) => (
                  <tr key={team.id} className="border-b border-slate-100 last:border-0">
                    <th scope="row" className="py-2 pr-4 font-medium text-slate-900">
                      {team.name}
                    </th>
                    {types.list!.map((type) => (
                      <td key={type.id} className="px-3 py-2 text-center">
                        <input
                          type="checkbox"
                          name="restricted"
                          value={`${team.id}:${type.id}`}
                          defaultChecked={isRestricted(team.id, type.id)}
                          aria-label={`Restrict ${type.name} for ${team.name}`}
                          className="size-4 accent-forest"
                        />
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <div className="mt-6 max-w-4xl">
        <button type="submit" disabled={saving} className={BUTTON_PRIMARY}>
          {saving ? 'Saving…' : 'Save rules'}
        </button>
        {error && <Banner tone="error">{error}</Banner>}
      </div>
    </form>
  )
}
