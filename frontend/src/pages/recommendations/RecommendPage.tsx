import { useRef, useState, type FormEvent } from 'react'
import { Check } from 'lucide-react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Banner, Field, Select, UnitField } from '../../components/form'
import { BUTTON_PRIMARY } from '../../components/styles'
import { ReserveLink, VehicleCard } from '../../components/VehicleCard'
import { useHubs } from '../../api/hubs'
import { recommend, type Recommendations } from '../../api/recommendations'

const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

type Errors = Partial<Record<'hubId' | 'load' | 'distance', string>>

const ordinal = (i: number) => ['1st', '2nd', '3rd'][i] ?? `${i + 1}th`

// the form field to go back to for each requirement the backend says no vehicle meets
const FIELD: Record<Recommendations['unmet'][number], string> = { loadKg: 'load', distanceKm: 'distance' }

// the backend takes whole kilograms and kilometres, more than 0
const positiveWhole = (value: FormDataEntryValue | null) => /^\d+$/.test(String(value)) && Number(value) > 0

function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!form.get('hubId')) errors.hubId = 'Choose the hub to collect from.'
  if (!positiveWhole(form.get('load'))) errors.load = 'Enter the load in whole kg, more than 0.'
  if (!positiveWhole(form.get('distance'))) errors.distance = 'Enter the total distance in whole km, more than 0.'
  return errors
}

export function RecommendPage() {
  const form = useRef<HTMLFormElement>(null)
  const hubs = useHubs()
  const [errors, setErrors] = useState<Errors>({})
  const [error, setError] = useState<string | null>(null)
  const [searching, setSearching] = useState(false)
  const [results, setResults] = useState<(Recommendations & { hubName: string }) | null>(null)

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    const found = validate(data)
    setErrors(found)
    setError(null)
    setResults(null)
    if (Object.keys(found).length) return
    const hubId = Number(data.get('hubId'))
    setSearching(true)
    try {
      const recommendation = await recommend({ hubId, loadKg: Number(data.get('load')), distanceKm: Number(data.get('distance')) })
      setResults({ ...recommendation, hubName: hubs.list?.find((h) => h.id === hubId)?.name ?? '' })
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setSearching(false)
    }
  }

  return (
    <FieldWorkerLayout active="Recommendations" breadcrumb="Field worker / Vehicle recommendations">
      <h1 className="text-3xl font-bold tracking-tight">Vehicle recommendations</h1>
      <p className="mt-3 text-sm text-slate-600">Compare vehicles by payload and range.</p>

      <form ref={form} onSubmit={(e) => void onSubmit(e)} noValidate aria-label="Task requirements" className={`${CARD} mt-6 max-w-5xl`}>
        <div className="grid items-start gap-x-4 gap-y-5 sm:grid-cols-[1fr_1fr_1fr_auto]">
          <Field label="Collection hub" error={errors.hubId ?? hubs.error}>
            <Select name="hubId" options={hubs.options} aria-invalid={!!errors.hubId} />
          </Field>
          <UnitField label="Estimated load" name="load" unit="kg" step="1" error={errors.load} />
          <UnitField label="Total distance" name="distance" unit="km" step="1" error={errors.distance} />
          <button type="submit" disabled={searching} className={`sm:mt-5.5 ${BUTTON_PRIMARY} h-11`}>
            {searching ? 'Searching…' : 'Find the best vehicle'}
          </button>
        </div>
        {error && <Banner tone="error">{error}</Banner>}
      </form>

      {results?.vehicles.length === 0 && (
        <NoMatch
          message={results.message}
          onAdjust={() => (form.current?.elements.namedItem(FIELD[results.unmet[0] ?? 'loadKg']) as HTMLInputElement).focus()}
        />
      )}

      {results && results.vehicles.length > 0 && (
        <section aria-labelledby="options" className="mt-8 max-w-5xl">
          <h2 id="options" className="text-lg font-semibold">
            {results.vehicles.length === 1 ? '1 option' : `${results.vehicles.length} options`} for your task
          </h2>
          <p className="mt-1 text-xs text-slate-600">Ranked by suitability · Payload and range checked</p>
          <ol className="mt-4 grid gap-4 md:grid-cols-2">
            {results.vehicles.map((v, i) => (
              <li key={v.id}>
                <VehicleCard
                  vehicle={{
                    id: v.id,
                    code: v.uniqueSerial,
                    name: v.type,
                    type: '',
                    hubName: results.hubName,
                    batteryPercent: v.batteryPercent,
                    rangeKm: v.autonomyKm,
                    payloadKg: v.maxLoadKg,
                  }}
                  badge={
                    <span className="inline-flex shrink-0 items-center gap-1.5 rounded-md bg-green-50 px-2 py-1 text-xs text-green-800">
                      <Check className="size-3" aria-hidden />
                      {ordinal(i)} choice
                    </span>
                  }
                >
                  <ReserveLink vehicleId={v.id}>{i === 0 ? 'Reserve recommendation' : `Reserve ${v.uniqueSerial}`}</ReserveLink>
                </VehicleCard>
              </li>
            ))}
          </ol>
        </section>
      )}
    </FieldWorkerLayout>
  )
}

function NoMatch({ message, onAdjust }: { message: string | null; onAdjust: () => void }) {
  return (
    <section aria-labelledby="no-match" className="mt-6 max-w-5xl rounded-xl border border-green-100 bg-[#e8f5eb] p-4 shadow-sm sm:p-8">
      <h2 id="no-match" className="text-2xl font-bold">
        No suitable vehicle available
      </h2>
      <p className="mt-4 text-sm text-slate-700">{message ?? 'No vehicle available meets these requirements.'}</p>
      <p className="mt-4 text-sm text-slate-700">Try a lighter load, a shorter distance or another collection hub.</p>
      <button type="button" onClick={onAdjust} className={`mt-8 ${BUTTON_PRIMARY}`}>
        Adjust load and distance
      </button>
    </section>
  )
}
