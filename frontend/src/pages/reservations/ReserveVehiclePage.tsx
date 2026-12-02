import { useState, type ReactNode } from 'react'
import { Check } from 'lucide-react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Field } from '../../components/form'
import { FIELD } from '../../components/styles'

const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const INPUT = `px-3 ${FIELD}`

type Mode = 'IMMEDIATE' | 'SCHEDULED'

// value for <input type="datetime-local">, in the browser's time zone
const localDateTime = (d: Date) => new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)

// TODO: load the vehicle with GET /vehicles/{id} once the backend has it
export function ReserveVehiclePage({ id }: { id: string }) {
  const [mode, setMode] = useState<Mode>('IMMEDIATE')
  const [collection] = useState(() => localDateTime(new Date()))

  return (
    <FieldWorkerLayout active="My reservations" breadcrumb="Field worker / Reserve a vehicle">
      <h1 className="text-3xl font-bold tracking-tight">Reserve a vehicle</h1>
      <p className="mt-3 text-sm text-slate-600">Vehicle {id}</p>

      <p role="status" className={`${CARD} mt-6 max-w-2xl text-sm text-slate-600`}>
        Vehicle details are not available yet.
      </p>

      <section aria-label="Reservation period" className={`${CARD} mt-4 max-w-2xl`}>
        <div role="group" aria-label="Reservation type" className="grid grid-cols-2 gap-1 rounded-lg bg-slate-100 p-1">
          <ModeButton selected={mode === 'IMMEDIATE'} onClick={() => setMode('IMMEDIATE')}>
            Immediate
          </ModeButton>
          <ModeButton selected={mode === 'SCHEDULED'} onClick={() => setMode('SCHEDULED')}>
            Scheduled
          </ModeButton>
        </div>

        {mode === 'IMMEDIATE' ? (
          <div className="mt-6 grid gap-x-4 gap-y-5 sm:grid-cols-2">
            <Field label="Collection" hint="Starts now.">
              <input type="datetime-local" value={collection} readOnly className={`${INPUT} bg-slate-50`} />
            </Field>
            <Field label="Expected return">
              <input type="datetime-local" name="returnAt" min={collection} className={INPUT} />
            </Field>
          </div>
        ) : (
          <div className="mt-6 grid gap-x-4 gap-y-5 sm:grid-cols-2">
            <Field label="Collection date" wide>
              <input type="date" name="date" min={collection.slice(0, 10)} className={INPUT} />
            </Field>
            <Field label="Start time">
              <input type="time" name="start" className={INPUT} />
            </Field>
            <Field label="End time">
              <input type="time" name="end" className={INPUT} />
            </Field>
          </div>
        )}
      </section>
    </FieldWorkerLayout>
  )
}

function ModeButton({ selected, onClick, children }: { selected: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-pressed={selected}
      onClick={onClick}
      className={`flex h-10 items-center justify-center gap-2 rounded-md text-sm font-medium transition-colors focus-visible:ring-2 focus-visible:ring-brand/40 focus-visible:outline-none ${
        selected ? 'bg-mint text-forest ring-1 ring-forest' : 'text-brand hover:bg-white'
      }`}
    >
      {selected && <Check className="size-4" aria-hidden />}
      {children}
    </button>
  )
}
