import { useState, type FormEvent } from 'react'
import { Banner, Field } from './form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from './styles'
import { createVehicleType, updateVehicleType, type VehicleType, type VehicleTypeFields } from '../api/vehicleTypes'
import type { ApiError } from '../api/users'

// keyed by the backend request fields, so server field errors land on the same inputs
type Errors = Partial<Record<keyof VehicleTypeFields, string>>

const NUMBERS = [
  ['batteryCapacity', 'Battery capacity', 'Wh'],
  ['maxLoad', 'Maximum load', 'kg'],
  ['autonomy', 'Range', 'km'],
] as const

/** The backend only takes whole numbers above 0. */
const positiveInt = (value: FormDataEntryValue | null) => (/^\d+$/.test(String(value).trim()) ? Number(value) || null : null)

function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!String(form.get('name')).trim()) errors.name = 'Enter the type name.'
  for (const [name, label, unit] of NUMBERS)
    if (!positiveInt(form.get(name))) errors[name] = `Enter the ${label.toLowerCase()} in ${unit}, as a whole number above 0.`
  return errors
}

interface Props {
  /** the type being edited; without it the dialog creates a new one */
  type?: VehicleType
  onSaved: () => void
  onClose: () => void
}

/** Create or edit a vehicle type in a modal. */
export function VehicleTypeDialog({ type, onSaved, onClose }: Props) {
  const [errors, setErrors] = useState<Errors>({})
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  async function save(data: FormData) {
    const fields: VehicleTypeFields = {
      name: String(data.get('name')).trim(),
      batteryCapacity: positiveInt(data.get('batteryCapacity'))!,
      maxLoad: positiveInt(data.get('maxLoad'))!,
      autonomy: positiveInt(data.get('autonomy'))!,
    }
    setSaving(true)
    try {
      await (type ? updateVehicleType(type.id, fields) : createVehicleType(fields))
      onSaved()
    } catch (err) {
      const { status, message, fieldErrors = {} } = err as ApiError
      if (status === 409 && fieldErrors.name) setErrors({ name: 'A vehicle type with this name already exists.' })
      else if (Object.keys(fieldErrors).length) setErrors(fieldErrors)
      else setError(message)
      setSaving(false)
    }
  }

  function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    const found = validate(data)
    setErrors(found)
    setError(null)
    if (!Object.keys(found).length) void save(data)
  }

  // a field stops being highlighted as soon as it is changed
  function clearError(e: FormEvent<HTMLFormElement>) {
    const name = (e.target as Element).getAttribute('name')
    setErrors(Object.fromEntries(Object.entries(errors).filter(([key]) => key !== name)))
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
      onKeyDown={(e) => e.key === 'Escape' && onClose()}
    >
      <form
        role="dialog"
        aria-modal="true"
        aria-labelledby="type-dialog"
        onSubmit={onSubmit}
        onChange={clearError}
        noValidate
        className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-lg"
      >
        <h2 id="type-dialog" className="text-lg font-semibold">
          {type ? `Edit ${type.name}` : 'New vehicle type'}
        </h2>
        {error && <Banner tone="error">{error}</Banner>}

        <div className="mt-5 grid gap-x-4 gap-y-5 sm:grid-cols-3">
          <Field label="Name" required error={errors.name} hint="Must be unique." wide>
            <input
              name="name"
              defaultValue={type?.name}
              maxLength={255}
              autoComplete="off"
              autoFocus
              aria-invalid={!!errors.name}
              className={`px-3 ${FIELD}`}
            />
          </Field>
          {NUMBERS.map(([name, label, unit]) => (
            <Field key={name} label={`${label} (${unit})`} required error={errors[name]}>
              <input
                name={name}
                defaultValue={type?.[name]}
                inputMode="numeric"
                autoComplete="off"
                aria-invalid={!!errors[name]}
                className={`px-3 ${FIELD}`}
              />
            </Field>
          ))}
        </div>

        <div className="mt-8 flex flex-wrap gap-3">
          <button type="submit" disabled={saving} className={BUTTON_PRIMARY}>
            {saving ? 'Saving…' : type ? 'Save changes' : 'Create type'}
          </button>
          <button type="button" onClick={onClose} className={BUTTON_SECONDARY}>
            Cancel
          </button>
        </div>
      </form>
    </div>
  )
}
