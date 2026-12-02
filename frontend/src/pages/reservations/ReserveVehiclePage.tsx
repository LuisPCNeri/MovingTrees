import { useState, type FormEvent, type ReactNode } from 'react'
import { Check } from 'lucide-react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Field, Select } from '../../components/form'
import { BUTTON_PRIMARY, FIELD } from '../../components/styles'
import type { Booking, ReservationRules, Vehicle } from '../../api/vehicles'
import { duration, euros, time } from '../../format'

const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const INPUT = `px-3 ${FIELD} aria-invalid:border-red-400 aria-invalid:bg-red-50`

type Mode = 'IMMEDIATE' | 'SCHEDULED'

// scheduled reservations start and end on the quarter hour
const SLOTS = Array.from({ length: 96 }, (_, i) => `${String(Math.floor(i / 4)).padStart(2, '0')}:${String((i % 4) * 15).padStart(2, '0')}`)

// value for <input type="datetime-local">, in the browser's time zone
const localDateTime = (d: Date) => new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)

interface Props {
  id: string
  vehicle?: Vehicle
  rules?: ReservationRules
  booked?: Booking[]
  /** a similar vehicle to offer when this one cannot be reserved */
  alternative?: Vehicle
  /** sends the reservation; a rejection's message is shown as the reason */
  onReserve?: (period: Booking) => Promise<unknown>
}

// TODO: load the vehicle and the rules once the backend has them
export function ReserveVehiclePage({ id, vehicle, rules, booked = [], alternative, onReserve }: Props) {
  const [mode, setMode] = useState<Mode>('IMMEDIATE')
  const [collection] = useState(() => localDateTime(new Date()))
  const [returnAt, setReturnAt] = useState('')
  const [day, setDay] = useState('')
  const [start, setStart] = useState('')
  const [end, setEnd] = useState('')
  const [sending, setSending] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const [rejection, setRejection] = useState<string | null>(null)

  const [from, to] = mode === 'IMMEDIATE' ? [collection, returnAt] : [day && start && `${day}T${start}`, day && end && `${day}T${end}`]
  const minutes = from && to ? (Date.parse(to) - Date.parse(from)) / 60_000 : 0
  const limit = rules && from ? new Date(Date.parse(from) + rules.maxDurationMinutes * 60_000) : undefined
  const overLimit = !!rules && minutes > rules.maxDurationMinutes
  const limitError = overLimit ? `Longer than the ${duration(rules.maxDurationMinutes)} limit.` : undefined

  const bookingsIn = (s: number, e: number) => booked.filter((b) => s < Date.parse(b.endAt) && e > Date.parse(b.startAt))
  const conflict = from && to ? bookingsIn(Date.parse(from), Date.parse(to))[0] : undefined
  const at = (t: string) => Date.parse(`${day}T${t}`)
  const bookedThatDay = day ? bookingsIn(at('00:00'), at('00:00') + 86_400_000) : []
  // a start inside a booking, or an end that would run into one, cannot be picked
  const startTaken = (t: string) => bookingsIn(at(t), at(t) + 1).length > 0
  const endTaken = (t: string) => bookingsIn(start ? at(start) : at(t) - 1, at(t)).length > 0

  function applyLimit() {
    const latest = localDateTime(limit!)
    if (mode === 'IMMEDIATE') setReturnAt(latest)
    else setEnd(latest.slice(11))
  }

  async function reserve(send: NonNullable<Props['onReserve']>) {
    setSending(true)
    try {
      await send({ startAt: new Date(from).toISOString(), endAt: new Date(to).toISOString() })
      setNotice('Reservation confirmed.')
    } catch (err) {
      setRejection((err as Error).message)
    } finally {
      setSending(false)
    }
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    setNotice(null)
    setRejection(null)
    // TODO: pass the reservations API call as onReserve once the backend has it
    if (onReserve) void reserve(onReserve)
    else setNotice('Reservations cannot be sent yet.')
  }

  return (
    <FieldWorkerLayout active="My reservations" breadcrumb="Field worker / Reserve a vehicle">
      <h1 className="text-3xl font-bold tracking-tight">Reserve a vehicle</h1>
      <p className="mt-3 text-sm text-slate-600">
        {vehicle ? `${vehicle.name} ${vehicle.code} · ${vehicle.hubName}` : `Vehicle ${id}`}
      </p>

      <div className="mt-6 grid max-w-5xl items-start gap-4 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        {vehicle ? (
          <VehicleCard vehicle={vehicle} />
        ) : (
          <p role="status" className={`${CARD} text-sm text-slate-600`}>
            Vehicle details are not available yet.
          </p>
        )}

        {rules &&
          (overLimit ? (
            <section role="alert" aria-labelledby="blocked" className={CARD}>
              <h2 id="blocked" className="text-lg font-semibold">
                Reservation blocked
              </h2>
              <p className="mt-3 text-xs font-medium tracking-wide text-slate-500 uppercase">Maximum duration</p>
              <p className="mt-3 text-sm text-slate-700">Maximum allowed: {duration(rules.maxDurationMinutes)}</p>
              <p className="text-sm text-slate-700">
                Requested: {duration(minutes)} · {time.format(new Date(from))}–{time.format(new Date(to))}
              </p>
            </section>
          ) : (
            <section aria-labelledby="rules" className="rounded-xl border border-green-100 bg-[#e8f5eb] p-4 shadow-sm sm:p-6">
              <h2 id="rules" className="text-lg font-semibold">
                Clear rules. No surprises.
              </h2>
              <p className="mt-3 text-sm text-slate-700">Maximum duration: {duration(rules.maxDurationMinutes)}</p>
              <p className="text-sm text-slate-700">Refundable deposit: {euros(rules.depositCents)}</p>
              <p className="text-sm text-slate-700">Overtime: {euros(rules.overtimeCentsPerMinute)} per minute</p>
            </section>
          ))}

        {/* a rejection is about the period that was sent, so it goes away as soon as the period changes */}
        <form onSubmit={onSubmit} onChange={() => setRejection(null)} aria-label="Reservation period" className={CARD}>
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
              <Field label="Expected return" error={limitError}>
                <input
                  type="datetime-local"
                  required
                  min={collection}
                  value={returnAt}
                  onChange={(e) => setReturnAt(e.target.value)}
                  aria-invalid={overLimit}
                  className={INPUT}
                />
              </Field>
            </div>
          ) : (
            <div className="mt-6 grid gap-x-4 gap-y-5 sm:grid-cols-2">
              <Field
                label="Collection date"
                hint={bookedThatDay.length ? `Already booked: ${bookedThatDay.map(period).join(', ')}` : undefined}
                wide
              >
                <input type="date" required min={collection.slice(0, 10)} value={day} onChange={(e) => setDay(e.target.value)} className={INPUT} />
              </Field>
              <Field label="Start time">
                <TimeSelect slots={SLOTS} value={start} onChange={setStart} taken={startTaken} />
              </Field>
              <Field label="End time" error={limitError}>
                <TimeSelect slots={SLOTS.filter((t) => t > start)} value={end} onChange={setEnd} taken={endTaken} invalid={overLimit} />
              </Field>
            </div>
          )}

          {conflict && (
            <div role="alert" className="mt-6 rounded-lg border border-red-300 bg-red-50 p-4 text-sm text-red-800">
              <p className="font-semibold">This time is unavailable</p>
              <p className="mt-1">
                {vehicle?.code ?? 'This vehicle'} is already reserved from {time.format(new Date(conflict.startAt))} to{' '}
                {time.format(new Date(conflict.endAt))}.
              </p>
            </div>
          )}

          {rules && (
            <p className="mt-6 flex items-center justify-between text-sm text-slate-700">
              Refundable deposit <span className="text-xl font-semibold text-slate-900">{euros(rules.depositCents)}</span>
            </p>
          )}

          {rejection && (
            <div role="alert" className="mt-6 rounded-lg border border-red-300 bg-red-50 p-4 text-sm text-red-800">
              <p className="font-semibold">Reservation rejected</p>
              <p className="mt-1">{rejection}</p>
            </div>
          )}

          <button type="submit" disabled={!vehicle || overLimit || !!conflict || sending} className={`mt-6 w-full ${BUTTON_PRIMARY}`}>
            {overLimit ? 'Reservation blocked' : sending ? 'Sending…' : 'Confirm reservation'}
          </button>
          {notice && (
            <p role="status" className="mt-3 text-sm text-slate-600">
              {notice}
            </p>
          )}
        </form>

        {vehicle && rules && (
          <section aria-labelledby="return" className={CARD}>
            <h2 id="return" className="text-lg font-semibold">
              Return to a hub
            </h2>
            <p className="mt-3 text-sm text-slate-700">{vehicle.hubName}</p>
            <p className="mt-3 text-sm text-slate-600">
              Collect within {rules.pickupWindowMinutes} minutes of the reservation start time.
            </p>
            {overLimit && (
              <>
                <p className="mt-3 text-sm text-red-700">Use a return time no later than {time.format(limit)}.</p>
                <button type="button" onClick={applyLimit} className={`mt-4 w-full ${BUTTON_PRIMARY}`}>
                  Use the {duration(rules.maxDurationMinutes)} limit
                </button>
              </>
            )}
          </section>
        )}

        {alternative && (conflict || rejection) && <AlternativeCard vehicle={alternative} />}
      </div>
    </FieldWorkerLayout>
  )
}

const period = (b: Booking) => `${time.format(new Date(b.startAt))}–${time.format(new Date(b.endAt))}`

interface TimeSelectProps {
  slots: string[]
  value: string
  onChange: (t: string) => void
  taken: (t: string) => boolean
  invalid?: boolean
}

function TimeSelect(props: TimeSelectProps) {
  return (
    <Select
      options={[]}
      required
      value={props.value}
      onChange={(e) => props.onChange(e.target.value)}
      aria-invalid={props.invalid}
      className="aria-invalid:border-red-400 aria-invalid:bg-red-50"
    >
      <option value="" disabled>
        Select a time
      </option>
      {props.slots.map((t) => {
        const taken = props.taken(t)
        return (
          <option key={t} value={t} disabled={taken}>
            {taken ? `${t} (booked)` : t}
          </option>
        )
      })}
    </Select>
  )
}

function VehicleCard({ vehicle: v }: { vehicle: Vehicle }) {
  return (
    <article aria-labelledby="vehicle" className={CARD}>
      <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
        {v.type} · {v.code}
      </p>
      <h2 id="vehicle" className="mt-2 text-xl font-semibold">
        {v.name}
      </h2>
      <p className="mt-2 text-sm text-slate-600">{v.hubName}</p>
      <p className="mt-4 flex gap-4 text-sm text-slate-700">
        <span>{v.batteryPercent}% battery</span>
        <span>{v.rangeKm} km</span>
        <span>{v.payloadKg} kg</span>
      </p>
      <div role="meter" aria-label="Battery" aria-valuenow={v.batteryPercent} className="mt-4 h-2 rounded-full bg-slate-200">
        <div className="h-full rounded-full bg-brand" style={{ width: `${v.batteryPercent}%` }} />
      </div>
    </article>
  )
}

function AlternativeCard({ vehicle: v }: { vehicle: Vehicle }) {
  return (
    <section aria-labelledby="alternative" className="rounded-xl border border-green-100 bg-[#e8f5eb] p-4 shadow-sm sm:p-6">
      <h2 id="alternative" className="text-lg font-semibold">
        An alternative for you
      </h2>
      <p className="mt-5 text-3xl font-bold">{v.code}</p>
      <p className="mt-2 text-sm text-slate-700">{v.name}</p>
      <p className="text-sm text-slate-700">
        {v.batteryPercent}% battery · {v.rangeKm} km range
      </p>
      <p className="text-sm text-slate-700">{v.payloadKg} kg payload</p>
      <a href={`/vehicles/${v.id}/reserve`} className={`mt-6 w-full ${BUTTON_PRIMARY}`}>
        Reserve {v.code}
      </a>
    </section>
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
