import { useState, type FormEvent } from 'react'
import { DialogForm } from './DialogForm'
import { Field, Select } from './form'
import { transferVehicle, useHubs } from '../api/hubs'
import type { FleetVehicle } from '../api/fleetVehicles'
import type { ApiError } from '../api/users'

interface Props {
  vehicle: FleetVehicle
  /** the hub the vehicle is at, left out of the destinations */
  fromHubId: number
  onDone: (moved: FleetVehicle) => void
  onClose: () => void
}

/** Moves a vehicle to another hub of the municipality. */
export function TransferDialog({ vehicle, fromHubId, onDone, onClose }: Props) {
  const hubs = useHubs()
  const [target, setTarget] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const destinations = hubs.options.filter(([id]) => id !== String(fromHubId))

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    if (!target) return setError('Choose the hub to move the vehicle to.')
    setSaving(true)
    setError(null)
    try {
      onDone(await transferVehicle(vehicle.id, Number(target)))
    } catch (err) {
      const { status, message } = err as ApiError
      // the destinations exclude the current hub, so a 409 means a trip holds the vehicle
      setError(status === 409 ? `${vehicle.uniqueSerial} is reserved or in use, so it can't be transferred until the trip ends.` : message)
      setSaving(false)
    }
  }

  return (
    <DialogForm
      title={`Transfer ${vehicle.uniqueSerial}`}
      error={error}
      saving={saving}
      submitLabel="Transfer"
      onSubmit={onSubmit}
      onClose={onClose}
    >
      <div className="mt-5">
        <Field label="Destination hub" required error={hubs.error}>
          <Select
            options={destinations}
            name="targetHubId"
            value={target}
            onChange={(e) => setTarget(e.target.value)}
            autoFocus
            className={target ? '' : 'text-slate-500'}
          >
            <option value="" disabled>
              {!hubs.list ? 'Loading hubs…' : destinations.length ? 'Select a hub' : 'No other hubs yet'}
            </option>
          </Select>
        </Field>
      </div>
    </DialogForm>
  )
}
