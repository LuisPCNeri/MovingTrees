import { useState, type FormEvent } from 'react'
import { ArrowRight, Check } from 'lucide-react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Banner, Field } from '../../components/form'
import { BUTTON_PRIMARY, FIELD } from '../../components/styles'
import { VehicleCard } from '../../components/VehicleCard'
import type { Vehicle } from '../../api/vehicles'

const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

type Errors = Partial<Record<'load' | 'distance', string>>

export interface TaskRequirements {
  loadKg: number
  distanceKm: number
}

const ordinal = (i: number) => ['1st', '2nd', '3rd'][i] ?? `${i + 1}th`

// both values must be positive numbers
function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!(Number(form.get('load')) > 0)) errors.load = 'Enter the load in kg, more than 0.'
  if (!(Number(form.get('distance')) > 0)) errors.distance = 'Enter the total distance in km, more than 0.'
  return errors
}

/** `onSearch` returns the suitable vehicles, best first. */
export function RecommendPage({ onSearch }: { onSearch?: (task: TaskRequirements) => Promise<Vehicle[]> }) {
  const [errors, setErrors] = useState<Errors>({})
  const [notice, setNotice] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [searching, setSearching] = useState(false)
  const [results, setResults] = useState<Vehicle[] | null>(null)

  async function search(find: NonNullable<typeof onSearch>, task: TaskRequirements) {
    setSearching(true)
    try {
      setResults(await find(task))
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setSearching(false)
    }
  }

  function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    const found = validate(form)
    setErrors(found)
    setNotice(null)
    setError(null)
    setResults(null)
    if (Object.keys(found).length) return
    // TODO: pass the recommendations API call as onSearch once the backend has it
    if (onSearch) void search(onSearch, { loadKg: Number(form.get('load')), distanceKm: Number(form.get('distance')) })
    else setNotice('Recommendations are not available yet.')
  }

  return (
    <FieldWorkerLayout active="Recommendations" breadcrumb="Field worker / Vehicle recommendations">
      <h1 className="text-3xl font-bold tracking-tight">Vehicle recommendations</h1>
      <p className="mt-3 text-sm text-slate-600">Compare vehicles by payload and range.</p>

      <form onSubmit={onSubmit} noValidate aria-label="Task requirements" className={`${CARD} mt-6 max-w-5xl`}>
        <div className="grid items-start gap-x-4 gap-y-5 sm:grid-cols-[1fr_1fr_auto]">
          <UnitField label="Estimated load" name="load" unit="kg" error={errors.load} />
          <UnitField label="Total distance" name="distance" unit="km" error={errors.distance} />
          <button type="submit" disabled={searching} className={`sm:mt-5.5 ${BUTTON_PRIMARY} h-11`}>
            {searching ? 'Searching…' : 'Find the best vehicle'}
          </button>
        </div>
        {notice && (
          <p role="status" className="mt-4 text-sm text-slate-600">
            {notice}
          </p>
        )}
        {error && <Banner tone="error">{error}</Banner>}
      </form>

      {results && results.length > 0 && (
        <section aria-labelledby="options" className="mt-8 max-w-5xl">
          <h2 id="options" className="text-lg font-semibold">
            {results.length === 1 ? '1 option' : `${results.length} options`} for your task
          </h2>
          <p className="mt-1 text-xs text-slate-600">Ranked by suitability · Payload and range checked</p>
          <ol className="mt-4 grid gap-4 md:grid-cols-2">
            {results.map((v, i) => (
              <li key={v.id}>
                <VehicleCard
                  vehicle={v}
                  badge={
                    <span className="inline-flex shrink-0 items-center gap-1.5 rounded-md bg-green-50 px-2 py-1 text-xs text-green-800">
                      <Check className="size-3" aria-hidden />
                      {ordinal(i)} choice
                    </span>
                  }
                >
                  <a
                    href={`/vehicles/${v.id}/reserve`}
                    className="mt-5 inline-flex items-center gap-1.5 text-sm font-semibold text-brand hover:underline"
                  >
                    {i === 0 ? 'Reserve recommendation' : `Reserve ${v.code}`}
                    <ArrowRight className="size-4" aria-hidden />
                  </a>
                </VehicleCard>
              </li>
            ))}
          </ol>
        </section>
      )}
    </FieldWorkerLayout>
  )
}

function UnitField({ label, name, unit, error }: { label: string; name: string; unit: string; error?: string }) {
  return (
    <Field label={label} error={error}>
      <span className="relative block">
        <input
          name={name}
          type="number"
          inputMode="decimal"
          min="0"
          step="any"
          aria-invalid={!!error}
          className={`pr-10 pl-3 ${FIELD} aria-invalid:border-red-400 aria-invalid:bg-red-50`}
        />
        <span className="pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-sm text-slate-500">{unit}</span>
      </span>
    </Field>
  )
}
