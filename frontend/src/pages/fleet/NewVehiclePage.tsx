import { useState, type FormEvent } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Field, Select } from '../../components/form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from '../../components/styles'
import { useVehicleTypes } from '../../api/useVehicleTypes'
import type { FleetVehicle } from '../../api/fleetVehicles'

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

  function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    setErrors(validate(new FormData(e.currentTarget)))
  }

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

      <form onSubmit={onSubmit} noValidate className="mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6">
        <h2 className="text-lg font-semibold">Vehicle details</h2>

        <div className="mt-5 grid gap-x-4 gap-y-5 sm:grid-cols-2">
          <Field label="Serial number" required error={errors.uniqueSerial} hint="Must be unique across the fleet." wide>
            <input name="uniqueSerial" maxLength={100} autoComplete="off" aria-invalid={!!errors.uniqueSerial} className={`px-3 ${FIELD}`} />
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
          <button type="submit" className={BUTTON_PRIMARY}>
            Save vehicle
          </button>
          <a href="/fleet/vehicles" className={BUTTON_SECONDARY}>
            Cancel
          </a>
        </div>
      </form>
    </AdminLayout>
  )
}
