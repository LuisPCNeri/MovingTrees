import { useState } from 'react'
import { Banner } from './form'
import { StatusHistory } from './StatusHistory'
import { BUTTON_DANGER, BUTTON_PRIMARY } from './styles'
import { setVehicleActive, type FleetVehicle } from '../api/fleetVehicles'
import type { ApiError } from '../api/users'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

const TABS = { activation: 'Activation', history: 'Status history' }

/** Activation control and status history; the backend refuses to deactivate a vehicle in use. */
export function VehicleLifecycle({ vehicle, onChange }: { vehicle: FleetVehicle; onChange: (vehicle: FleetVehicle) => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [tab, setTab] = useState<keyof typeof TABS>('activation')
  const inUse = vehicle.status === 'IN_USE'

  async function toggle() {
    setBusy(true)
    setError(null)
    setNotice(null)
    try {
      const updated = await setVehicleActive(vehicle.id, !vehicle.active)
      onChange(updated)
      setNotice(updated.active ? 'Vehicle activated.' : 'Vehicle deactivated.')
    } catch (err) {
      // a 409 names what blocks it, e.g. an open maintenance ticket or a low battery
      setError((err as ApiError).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <section aria-labelledby="lifecycle" className={CARD}>
      <h2 id="lifecycle" className="text-lg font-semibold">
        Lifecycle
      </h2>
      <div role="tablist" aria-label="Lifecycle" className="mt-4 flex gap-1 border-b border-slate-200">
        {Object.entries(TABS).map(([key, label]) => (
          <button
            key={key}
            type="button"
            role="tab"
            id={`tab-${key}`}
            aria-selected={tab === key}
            aria-controls={`panel-${key}`}
            onClick={() => setTab(key as keyof typeof TABS)}
            className={`-mb-px border-b-2 px-3 py-2 text-sm ${
              tab === key ? 'border-brand font-semibold text-forest' : 'border-transparent text-slate-600 hover:text-slate-900'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'history' ? (
        <div role="tabpanel" id="panel-history" aria-labelledby="tab-history">
          <StatusHistory vehicleId={vehicle.id} />
        </div>
      ) : (
        <div role="tabpanel" id="panel-activation" aria-labelledby="tab-activation">
          <p className="mt-4 text-sm text-slate-600">
            {vehicle.active
              ? 'Active. Field workers can reserve it whenever it is available.'
              : 'Deactivated. Field workers no longer see it among the vehicles they can reserve.'}
          </p>
          {error && <Banner tone="error">{error}</Banner>}
          {notice && <Banner tone="success">{notice}</Banner>}

          {vehicle.active ? (
            <>
              <button
                type="button"
                disabled={busy || inUse}
                onClick={() => void toggle()}
                className={`mt-5 border border-red-300 bg-white text-red-700 hover:bg-red-50 ${BUTTON_DANGER}`}
              >
                Deactivate vehicle
              </button>
              {inUse && <p className="mt-2 text-xs text-slate-600">A vehicle in use can't be deactivated until the trip ends.</p>}
            </>
          ) : (
            <button type="button" disabled={busy} onClick={() => void toggle()} className={`mt-5 ${BUTTON_PRIMARY}`}>
              Activate vehicle
            </button>
          )}
        </div>
      )}
    </section>
  )
}
