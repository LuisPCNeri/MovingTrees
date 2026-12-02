import { useState, type FormEvent } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Field } from '../../components/form'
import { BUTTON_PRIMARY, FIELD } from '../../components/styles'

const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

type Errors = Partial<Record<'load' | 'distance', string>>

// both values must be positive numbers
function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!(Number(form.get('load')) > 0)) errors.load = 'Enter the load in kg, more than 0.'
  if (!(Number(form.get('distance')) > 0)) errors.distance = 'Enter the total distance in km, more than 0.'
  return errors
}

export function RecommendPage() {
  const [errors, setErrors] = useState<Errors>({})
  const [notice, setNotice] = useState<string | null>(null)

  function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const found = validate(new FormData(e.currentTarget))
    setErrors(found)
    // TODO: ask the backend for recommendations once it has an endpoint for them
    setNotice(Object.keys(found).length ? null : 'Recommendations are not available yet.')
  }

  return (
    <FieldWorkerLayout active="Recommendations" breadcrumb="Field worker / Vehicle recommendations">
      <h1 className="text-3xl font-bold tracking-tight">Vehicle recommendations</h1>
      <p className="mt-3 text-sm text-slate-600">Compare vehicles by payload and range.</p>

      <form onSubmit={onSubmit} noValidate aria-label="Task requirements" className={`${CARD} mt-6 max-w-5xl`}>
        <div className="grid items-start gap-x-4 gap-y-5 sm:grid-cols-[1fr_1fr_auto]">
          <UnitField label="Estimated load" name="load" unit="kg" error={errors.load} />
          <UnitField label="Total distance" name="distance" unit="km" error={errors.distance} />
          <button type="submit" className={`sm:mt-5.5 ${BUTTON_PRIMARY} h-11`}>
            Find the best vehicle
          </button>
        </div>
        {notice && (
          <p role="status" className="mt-4 text-sm text-slate-600">
            {notice}
          </p>
        )}
      </form>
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
