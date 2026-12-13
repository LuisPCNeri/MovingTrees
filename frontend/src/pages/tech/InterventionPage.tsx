import { useCallback, useState, type FormEvent } from 'react'
import { TechnicianLayout } from '../../components/AdminLayout'
import { ConfirmBox } from '../../components/ConfirmBox'
import { Banner, Field } from '../../components/form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from '../../components/styles'
import { useLoad } from '../../components/useLoad'
import type { ApiError } from '../../api/users'
import {
  advanceTicket,
  faultName,
  INTERVENTION_LABELS,
  listMyTickets,
  NEXT_STATUS,
  recordIntervention,
  type AssignedTicket,
  type InterventionType,
} from '../../api/tickets'

const CARD = 'mt-4 max-w-xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm'
const MAX_NOTES = 2000

export function InterventionPage({ id }: { id: string }) {
  const { data, error } = useLoad(
    useCallback((signal: AbortSignal) => listMyTickets(signal).then((mine) => mine.find((t) => String(t.id) === id) ?? null), [id]),
  )

  return (
    <TechnicianLayout active="My repairs" breadcrumb="Technician / My repairs">
      <a href={`/tech/tickets/${id}`} className="text-sm text-blue-700 hover:underline">
        ← Ticket #{id}
      </a>
      <h1 className="mt-2 text-2xl font-bold tracking-tight sm:text-3xl">Record work</h1>
      {data ? (
        <Work ticket={data} />
      ) : (
        <p role={error || data === null ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {data === null ? 'This ticket is closed or no longer assigned to you.' : (error?.message ?? 'Loading…')}
        </p>
      )}
    </TechnicianLayout>
  )
}

function Work({ ticket: t }: { ticket: AssignedTicket }) {
  const [type, setType] = useState<InterventionType | ''>('')
  const [notes, setNotes] = useState('')
  const [errors, setErrors] = useState<{ type?: string; notes?: string }>({})
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState<string | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const [status, setStatus] = useState(t.status)
  const [confirming, setConfirming] = useState(false)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setDone(null)
    setFailure(null)
    const found = {
      type: type ? undefined : 'Choose what you did.',
      notes: type === 'REPAIR' && !notes.trim() ? 'Describe the repair.' : undefined,
    }
    setErrors(found)
    if (!type || found.notes) return
    setBusy(true)
    try {
      await recordIntervention(String(t.id), { type, notes: notes.trim() || null })
      setDone(`${INTERVENTION_LABELS[type]} recorded.`)
      setType('')
      setNotes('')
    } catch (err) {
      const { message, fieldErrors } = err as ApiError
      setFailure(fieldErrors?.notes ?? fieldErrors?.repairNotesPresent ?? message)
    } finally {
      setBusy(false)
    }
  }

  // the backend only moves one step at a time: open → in progress → resolved → closed
  async function close() {
    setConfirming(false)
    setFailure(null)
    setBusy(true)
    try {
      for (let next = NEXT_STATUS[status]; next; next = NEXT_STATUS[next]) {
        await advanceTicket(t.id, next)
        setStatus(next)
      }
    } catch (err) {
      setFailure((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  if (status === 'CLOSED')
    return (
      <div className={CARD}>
        <Banner tone="success">
          Ticket #{t.id} closed. {t.vehicleSerial} returns to service once no other ticket is open for it.
        </Banner>
        <a href="/tech/tickets" className={`mt-4 inline-flex ${BUTTON_SECONDARY}`}>
          Back to my repairs
        </a>
      </div>
    )

  return (
    <>
      <p className="mt-2 text-sm text-slate-600">
        {faultName(t.type)} on {t.vehicleSerial} · {t.hubName ?? 'Not at a hub'}
      </p>
      <form onSubmit={(e) => void onSubmit(e)} noValidate aria-label="Intervention" className={CARD}>
        <fieldset aria-describedby={errors.type ? 'type-error' : undefined}>
          <legend className="text-xs font-medium text-slate-700">What did you do? *</legend>
          <div className="mt-2 grid gap-2">
            {Object.entries(INTERVENTION_LABELS).map(([value, label]) => (
              <label
                key={value}
                className="flex min-h-11 items-center gap-3 rounded-lg border border-slate-200 px-3 text-sm has-checked:border-forest has-checked:bg-mint/30"
              >
                <input
                  type="radio"
                  name="type"
                  value={value}
                  checked={type === value}
                  onChange={() => setType(value as InterventionType)}
                  className="size-4 accent-forest"
                />
                {label}
              </label>
            ))}
          </div>
          {errors.type && (
            <p id="type-error" className="mt-1.5 text-xs text-red-700">
              {errors.type}
            </p>
          )}
        </fieldset>

        <div className="mt-5 grid">
          <Field label="Notes" required={type === 'REPAIR'} error={errors.notes} hint={`${notes.length}/${MAX_NOTES}`}>
            <textarea
              rows={4}
              maxLength={MAX_NOTES}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              aria-invalid={!!errors.notes}
              className={`${FIELD} h-auto px-3 py-2`}
            />
          </Field>
        </div>

        <button type="submit" disabled={busy} className={`mt-5 w-full ${BUTTON_PRIMARY}`}>
          Record intervention
        </button>
        {done && <Banner tone="success">{done}</Banner>}
      </form>

      <section aria-labelledby="close" className={CARD}>
        <h2 id="close" className="text-lg font-semibold">
          Finish the repair
        </h2>
        <p className="mt-1 text-sm text-slate-600">Close the ticket when the vehicle is ready to be used again.</p>
        {confirming ? (
          <ConfirmBox confirmLabel="Yes, close ticket" onConfirm={() => void close()} onCancel={() => setConfirming(false)}>
            Close ticket #{t.id}? No more work can be recorded on it.
          </ConfirmBox>
        ) : (
          <button type="button" disabled={busy} onClick={() => setConfirming(true)} className={`mt-4 w-full ${BUTTON_SECONDARY}`}>
            Close ticket
          </button>
        )}
      </section>
      {failure && <Banner tone="error">{failure}</Banner>}
    </>
  )
}
