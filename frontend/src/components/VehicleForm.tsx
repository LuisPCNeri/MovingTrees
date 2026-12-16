import { useRef, useState } from 'react'
import { Bike, CircleAlert } from 'lucide-react'
import { Banner, Field, NotSaved, Select } from './form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from './styles'
import { useHubs } from '../api/hubs'
import { useVehicleTypes } from '../api/useVehicleTypes'
import { VEHICLE_STATUS_LABELS, type FleetVehicle, type VehicleStatus } from '../api/fleetVehicles'
import { useFormErrors } from './useFormErrors'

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
  /** blocks every field, e.g. while the vehicle is on a trip */
  locked?: boolean
  onSave: (fields: VehicleFields) => Promise<void>
}

/** Vehicle details form with per-field errors and a "Vehicle not saved" summary. */
export function VehicleForm({ vehicle, locked, onSave }: Props) {
  const types = useVehicleTypes()
  const hubs = useHubs()
  const [typeId, setTypeId] = useState(vehicle ? String(vehicle.type.id) : '')
  const [hubId, setHubId] = useState(vehicle?.hub ? String(vehicle.hub.id) : '')
  const [status, setStatus] = useState<string>(vehicle?.status ?? '')
  // a 409 on the serial means it is taken; a 409 without field errors is a vehicle on a trip
  const { errors, error, saving, onSubmit, clearError } = useFormErrors(validate, ['uniqueSerial', 'This serial number is already in use.'])
  const form = useRef<HTMLFormElement>(null)
  // while the hubs load, an edited vehicle still shows its current hub
  const hubOptions: [string, string][] = hubs.list ? hubs.options : vehicle?.hub ? [[String(vehicle.hub.id), vehicle.hub.name]] : []

  const save = onSubmit((data) =>
    onSave({
      uniqueSerial: String(data.get('uniqueSerial')).trim(),
      vehicleTypeId: Number(typeId),
      hubId: Number(hubId),
      ...(vehicle && { status: status as VehicleStatus }),
    }),
  )

  // back to the first highlighted field
  const correct = () => form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  const messages = Object.values(errors)

  return (
    <div className="mt-6 grid max-w-6xl items-start gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
      <form
        ref={form}
        onSubmit={save}
        onChange={clearError}
        noValidate
        aria-labelledby="vehicle-form"
        className="card relative overflow-hidden p-5 sm:p-7"
      >
        <span aria-hidden className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-forest via-brand to-gold" />
        <div className="flex items-center gap-3">
          <span aria-hidden className="grid size-10 place-items-center rounded-2xl bg-mint/45 text-forest">
            <Bike className="size-5" />
          </span>
          <h2 id="vehicle-form" className="text-xl">
            {vehicle ? 'Edit vehicle' : 'Vehicle details'}
          </h2>
        </div>
        {error && <Banner tone="error">{error}</Banner>}

        <fieldset disabled={locked} className="mt-6 grid gap-x-4 gap-y-5 sm:grid-cols-2">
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
          <Field label={vehicle ? 'Hub' : 'Initial hub'} required error={errors.hubId ?? hubs.error}>
            <Select
              options={hubOptions}
              name="hubId"
              value={hubId}
              onChange={(e) => setHubId(e.target.value)}
              aria-invalid={!!errors.hubId}
              className={hubId ? '' : 'text-slate-500'}
            >
              <option value="" disabled>
                {hubs.list ? 'Select a hub' : 'Loading hubs…'}
              </option>
            </Select>
          </Field>
          {vehicle && (
            <Field label="Status" required error={errors.status}>
              <Select options={STATUS_OPTIONS} name="status" value={status} onChange={(e) => setStatus(e.target.value)} />
            </Field>
          )}
        </fieldset>

        {!vehicle && <p className="mt-6 text-xs text-slate-500">* Required fields. New vehicles start as available.</p>}

        <div className="mt-8 flex flex-wrap gap-3">
          <button type="submit" disabled={saving || locked} className={BUTTON_PRIMARY}>
            {saving ? 'Saving…' : vehicle ? 'Save changes' : 'Save vehicle'}
          </button>
          <a href="/fleet/vehicles" className={BUTTON_SECONDARY}>
            {vehicle ? 'Back to vehicles' : 'Cancel'}
          </a>
        </div>
      </form>

      {messages.length > 0 && <NotSaved title="Vehicle not saved" messages={messages} onCorrect={correct} />}
      {!messages.length && !vehicle && (
        <aside className="hidden rounded-2xl border border-line/70 bg-mint/20 p-5 lg:block">
          <p className="flex items-center gap-2 text-xs font-bold tracking-[0.14em] text-slate-600 uppercase">
            <CircleAlert className="size-3.5" aria-hidden />
            Registration note
          </p>
          <p className="mt-3 text-sm leading-relaxed text-slate-500">
            The serial is printed on the frame. New vehicles become available to field workers the moment they are saved.
          </p>
        </aside>
      )}
    </div>
  )
}
