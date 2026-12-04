import { useRef, useState, type FormEvent } from 'react'
import { Banner, Field, Select } from './form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from './styles'
import { useVehicleTypes } from '../api/useVehicleTypes'
import { VEHICLE_STATUS_LABELS, type FleetVehicle, type VehicleStatus } from '../api/fleetVehicles'
import type { ApiError } from '../api/users'

export type Hub = NonNullable<FleetVehicle['hub']>
export interface VehicleFields {
  uniqueSerial: string
  vehicleTypeId: number
  hubId: number
  /** only sent when editing; new vehicles start as available */
  status?: VehicleStatus
}
// keyed by the backend request fields, so server field errors land on the same inputs
type Errors = Partial<Record<keyof VehicleFields, string>>
// reserved and in use are set by trips, not by the operator
const STATUS_OPTIONS = (['AVAILABLE', 'MAINTENANCE', 'OUT_OF_SERVICE'] as const).map(
  (s) => [s, VEHICLE_STATUS_LABELS[s]] as [string, string],
)

function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!String(form.get('uniqueSerial')).trim()) errors.uniqueSerial = 'Enter the serial number.'
  if (!form.get('vehicleTypeId')) errors.vehicleTypeId = 'Choose a vehicle type.'
  if (!form.get('hubId')) errors.hubId = 'Choose the hub where the vehicle starts.'
  return errors
}

interface Props {
  /** the vehicle being edited; without it the form registers a new one */
  vehicle?: FleetVehicle
  hubs?: Hub[]
  /** blocks every field, e.g. while the vehicle is on a trip */
  locked?: boolean
  onSave: (fields: VehicleFields) => Promise<void>
}

/** Vehicle details form with per-field errors and a "Vehicle not saved" summary. */
export function VehicleForm({ vehicle, hubs, locked, onSave }: Props) {
  const types = useVehicleTypes()
  const [typeId, setTypeId] = useState(vehicle ? String(vehicle.type.id) : '')
  const [hubId, setHubId] = useState(vehicle?.hub ? String(vehicle.hub.id) : '')
  const [status, setStatus] = useState<string>(vehicle?.status ?? '')
  const [errors, setErrors] = useState<Errors>({})
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const form = useRef<HTMLFormElement>(null)
  // until GET /hubs exists an edited vehicle can at least stay at its current hub
  const hubOptions = (hubs ?? (vehicle?.hub ? [vehicle.hub] : [])).map((h) => [String(h.id), h.name] as [string, string])

  async function save(data: FormData) {
    setSaving(true)
    try {
      await onSave({
        uniqueSerial: String(data.get('uniqueSerial')).trim(),
        vehicleTypeId: Number(typeId),
        hubId: Number(hubId),
        ...(vehicle && { status: status as VehicleStatus }),
      })
    } catch (err) {
      const { status, message, fieldErrors = {} } = err as ApiError
      // 409 with a serial error = the serial is taken; a 409 without one is a vehicle on a trip
      if (status === 409 && fieldErrors.uniqueSerial) setErrors({ uniqueSerial: 'This serial number is already in use.' })
      else if (Object.keys(fieldErrors).length) setErrors(fieldErrors)
      else setError(message)
    } finally {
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

  // back to the first highlighted field
  const correct = () => form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  const messages = Object.values(errors)

  return (
    <div className="mt-6 grid max-w-5xl items-start gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
      <form
        ref={form}
        onSubmit={onSubmit}
        onChange={clearError}
        noValidate
        aria-labelledby="vehicle-form"
        className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6"
      >
        <h2 id="vehicle-form" className="text-lg font-semibold">
          {vehicle ? 'Edit vehicle' : 'Vehicle details'}
        </h2>
        {error && <Banner tone="error">{error}</Banner>}

        <fieldset disabled={locked} className="mt-5 grid gap-x-4 gap-y-5 sm:grid-cols-2">
          <Field label="Serial number" required error={errors.uniqueSerial} hint="Must be unique across the fleet." wide>
            <input
              name="uniqueSerial"
              defaultValue={vehicle?.uniqueSerial}
              maxLength={100}
              autoComplete="off"
              aria-invalid={!!errors.uniqueSerial}
              className={`px-3 ${FIELD} disabled:bg-slate-50`}
            />
          </Field>
          <Field label="Type" required error={errors.vehicleTypeId ?? types.error}>
            <Select
              options={types.options}
              name="vehicleTypeId"
              value={typeId}
              onChange={(e) => setTypeId(e.target.value)}
              aria-invalid={!!errors.vehicleTypeId}
              className={typeId ? '' : 'text-slate-500'}
            >
              <option value="" disabled>
                {types.list ? 'Select a type' : 'Loading types…'}
              </option>
            </Select>
          </Field>
          <Field label={vehicle ? 'Hub' : 'Initial hub'} required error={errors.hubId}>
            <Select
              options={hubOptions}
              name="hubId"
              value={hubId}
              onChange={(e) => setHubId(e.target.value)}
              aria-invalid={!!errors.hubId}
              className={hubId ? '' : 'text-slate-500'}
            >
              <option value="" disabled>
                {hubOptions.length ? 'Select a hub' : 'Hubs are not available yet'}
              </option>
            </Select>
          </Field>
          {vehicle && (
            <Field label="Status" required error={errors.status}>
              <Select options={STATUS_OPTIONS} name="status" value={status} onChange={(e) => setStatus(e.target.value)} />
            </Field>
          )}
        </fieldset>

        {!vehicle && <p className="mt-6 text-xs text-slate-600">* Required fields. New vehicles start as available.</p>}

        <div className="mt-8 flex flex-wrap gap-3">
          <button type="submit" disabled={saving || locked} className={BUTTON_PRIMARY}>
            {saving ? 'Saving…' : vehicle ? 'Save changes' : 'Save vehicle'}
          </button>
          <a href="/fleet/vehicles" className={BUTTON_SECONDARY}>
            {vehicle ? 'Back to vehicles' : 'Cancel'}
          </a>
        </div>
      </form>

      {messages.length > 0 && (
        <aside role="alert" aria-labelledby="not-saved" className="rounded-xl border border-red-300 bg-red-50 p-5 shadow-sm">
          <h2 id="not-saved" className="text-lg font-semibold">
            Vehicle not saved
          </h2>
          <p className="mt-3 text-sm text-slate-600">Fix the highlighted fields:</p>
          <ul className="mt-3 list-inside list-disc space-y-1 text-sm text-red-700">
            {messages.map((m) => (
              <li key={m}>{m}</li>
            ))}
          </ul>
          <button type="button" onClick={correct} className={`mt-5 w-full ${BUTTON_SECONDARY}`}>
            Correct values
          </button>
        </aside>
      )}
    </div>
  )
}
