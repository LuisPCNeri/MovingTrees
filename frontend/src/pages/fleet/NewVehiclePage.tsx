import { useRef, useState, type FormEvent } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner, Field, Select } from '../../components/form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from '../../components/styles'
import { useVehicleTypes } from '../../api/useVehicleTypes'
import { createVehicle, type FleetVehicle } from '../../api/fleetVehicles'
import type { ApiError } from '../../api/users'

type Hub = FleetVehicle['hub']
// keyed by the backend request fields, so server field errors land on the same inputs
type Errors = Partial<Record<'uniqueSerial' | 'vehicleTypeId' | 'hubId', string>>

function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!String(form.get('uniqueSerial')).trim()) errors.uniqueSerial = 'Enter the serial number.'
  if (!form.get('vehicleTypeId')) errors.vehicleTypeId = 'Choose a vehicle type.'
  if (!form.get('hubId')) errors.hubId = 'Choose the hub where the vehicle starts.'
  return errors
}

// TODO: load the hubs from GET /hubs once the backend has it
export function NewVehiclePage({ hubs }: { hubs?: Hub[] }) {
  const types = useVehicleTypes()
  const [typeId, setTypeId] = useState('')
  const [hubId, setHubId] = useState('')
  const [errors, setErrors] = useState<Errors>({})
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const form = useRef<HTMLFormElement>(null)

  async function save(data: FormData) {
    setSaving(true)
    try {
      await createVehicle({
        uniqueSerial: String(data.get('uniqueSerial')).trim(),
        vehicleTypeId: Number(data.get('vehicleTypeId')),
        hubId: Number(data.get('hubId')),
      })
      location.assign('/fleet/vehicles')
    } catch (err) {
      const { status, message, fieldErrors } = err as ApiError
      // 409 = the serial is taken; the backend only says "must be unique"
      if (status === 409) setErrors({ uniqueSerial: 'This serial number is already in use.' })
      else if (Object.keys(fieldErrors ?? {}).length) setErrors(fieldErrors)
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

  // back to the first highlighted field
  const correct = () => form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  const messages = Object.values(errors)

  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicles">
      <h1 className="text-3xl font-bold tracking-tight">Register vehicle</h1>
      <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
        <a href="/fleet/vehicles" className="hover:text-brand hover:underline">
          Vehicles
        </a>
        <span aria-hidden> / </span>
        <span aria-current="page">New registration</span>
      </nav>

      <div className="mt-6 grid max-w-5xl items-start gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
        <form
          ref={form}
          onSubmit={onSubmit}
          onChange={clearError}
          noValidate
          className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6"
        >
          <h2 className="text-lg font-semibold">Vehicle details</h2>
          {error && <Banner tone="error">{error}</Banner>}

          <div className="mt-5 grid gap-x-4 gap-y-5 sm:grid-cols-2">
            <Field label="Serial number" required error={errors.uniqueSerial} hint="Must be unique across the fleet." wide>
              <input
                name="uniqueSerial"
                maxLength={100}
                autoComplete="off"
                aria-invalid={!!errors.uniqueSerial}
                className={`px-3 ${FIELD}`}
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
            <Field label="Initial hub" required error={errors.hubId}>
              <Select
                options={(hubs ?? []).map((h) => [String(h.id), h.name])}
                name="hubId"
                value={hubId}
                onChange={(e) => setHubId(e.target.value)}
                aria-invalid={!!errors.hubId}
                className={hubId ? '' : 'text-slate-500'}
              >
                <option value="" disabled>
                  {hubs ? 'Select a hub' : 'Hubs are not available yet'}
                </option>
              </Select>
            </Field>
          </div>

          <p className="mt-6 text-xs text-slate-600">* Required fields. New vehicles start as available.</p>

          <div className="mt-8 flex flex-wrap gap-3">
            <button type="submit" disabled={saving} className={BUTTON_PRIMARY}>
              {saving ? 'Saving…' : 'Save vehicle'}
            </button>
            <a href="/fleet/vehicles" className={BUTTON_SECONDARY}>
              Cancel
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
    </AdminLayout>
  )
}
