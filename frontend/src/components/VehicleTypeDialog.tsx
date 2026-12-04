import { DialogForm } from './DialogForm'
import { Field } from './form'
import { FIELD } from './styles'
import { useFormErrors } from './useFormErrors'
import { createVehicleType, updateVehicleType, type VehicleType, type VehicleTypeFields } from '../api/vehicleTypes'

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
  const { errors, error, saving, onSubmit, clearError } = useFormErrors(validate, ['name', 'A vehicle type with this name already exists.'])

  const save = onSubmit(async (data) => {
    const fields: VehicleTypeFields = {
      name: String(data.get('name')).trim(),
      batteryCapacity: positiveInt(data.get('batteryCapacity'))!,
      maxLoad: positiveInt(data.get('maxLoad'))!,
      autonomy: positiveInt(data.get('autonomy'))!,
    }
    await (type ? updateVehicleType(type.id, fields) : createVehicleType(fields))
    onSaved()
  })

  return (
    <DialogForm
      title={type ? `Edit ${type.name}` : 'New vehicle type'}
      error={error}
      saving={saving}
      submitLabel={type ? 'Save changes' : 'Create type'}
      onSubmit={save}
      onChange={clearError}
      onClose={onClose}
    >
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
    </DialogForm>
  )
}
