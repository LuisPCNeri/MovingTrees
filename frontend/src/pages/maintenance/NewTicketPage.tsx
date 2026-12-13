import { useCallback, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb } from '../../components/Details'
import { Banner, Field, Select } from '../../components/form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY } from '../../components/styles'
import { useFormErrors } from '../../components/useFormErrors'
import { useLoad } from '../../components/useLoad'
import { dateTime } from '../../format'
import { listVehicles } from '../../api/fleetVehicles'
import {
  createTicket,
  DEFAULT_REPAIR_HOURS,
  FAULT_TYPES,
  faultName,
  SEVERITY_LABELS,
  type NewTicket,
  type Ticket,
  type TicketSeverity,
} from '../../api/tickets'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const FAULT_OPTIONS: [string, string][] = FAULT_TYPES.map((t) => [t, faultName(t)])
const SEVERITY_OPTIONS = Object.entries(SEVERITY_LABELS)
type Errors = Partial<Record<keyof NewTicket, string>>

function validate(data: FormData): Errors {
  const errors: Errors = {}
  if (!data.get('vehicleId')) errors.vehicleId = 'Choose the vehicle.'
  if (!data.get('type')) errors.type = 'Choose the fault type.'
  if (!data.get('severity')) errors.severity = 'Choose the severity.'
  return errors
}

export function NewTicketPage() {
  // shortcut: the selector lists the first 100 vehicles (the API maximum), add a search when fleets grow past that
  const vehicles = useLoad(useCallback((signal: AbortSignal) => listVehicles({ page: 0, size: 100 }, signal), []))
  const { errors, error, saving, onSubmit, clearError } = useFormErrors(validate, ['vehicleId', 'This vehicle cannot get a new ticket.'])
  const [severity, setSeverity] = useState<TicketSeverity | ''>('')
  const [created, setCreated] = useState<Ticket | null>(null)
  const [openedAt] = useState(Date.now)

  const save = onSubmit(async (data) => {
    setCreated(
      await createTicket({
        vehicleId: Number(data.get('vehicleId')),
        type: data.get('type') as NewTicket['type'],
        severity: data.get('severity') as TicketSeverity,
      }),
    )
  })

  const vehicleOptions: [string, string][] = (vehicles.data?.content ?? []).map((v) => [String(v.id), `${v.uniqueSerial} · ${v.type.name}`])

  return (
    <AdminLayout active="Maintenance" breadcrumb="Municipality / Maintenance">
      <h1 className="text-3xl font-bold tracking-tight">New ticket</h1>
      <Breadcrumb href="/maintenance" parent="Maintenance" current="New ticket" />

      {created ? (
        <div className={CARD}>
          <Banner tone="success">
            Ticket #{created.id} opened for {created.vehicleSerial}. Repair it by {dateTime(created.deadline)}.
          </Banner>
          <div className="mt-6 flex flex-wrap gap-3">
            <a href="/maintenance" className={BUTTON_PRIMARY}>
              Back to the queue
            </a>
            <a href="/maintenance/new" className={BUTTON_SECONDARY}>
              Open another ticket
            </a>
          </div>
        </div>
      ) : (
        <form onSubmit={save} onChange={clearError} noValidate aria-label="New ticket" className={CARD}>
          <div className="grid gap-x-4 gap-y-5 sm:grid-cols-2">
            <Field label="Vehicle" required wide error={errors.vehicleId ?? (vehicles.error ? 'Could not load vehicles.' : undefined)}>
              <Select name="vehicleId" options={vehicleOptions} defaultValue="" aria-invalid={!!errors.vehicleId}>
                <option value="" disabled>
                  Choose a vehicle
                </option>
              </Select>
            </Field>
            <Field label="Fault type" required error={errors.type}>
              <Select name="type" options={FAULT_OPTIONS} defaultValue="" aria-invalid={!!errors.type}>
                <option value="" disabled>
                  Choose a fault
                </option>
              </Select>
            </Field>
            <Field label="Severity" required error={errors.severity}>
              <Select
                name="severity"
                options={SEVERITY_OPTIONS}
                value={severity}
                onChange={(e) => setSeverity(e.target.value as TicketSeverity)}
                aria-invalid={!!errors.severity}
              >
                <option value="" disabled>
                  Choose a severity
                </option>
              </Select>
            </Field>
          </div>

          {severity && (
            <p role="status" className="mt-5 rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700">
              {SEVERITY_LABELS[severity]} tickets are due within {DEFAULT_REPAIR_HOURS[severity]} h, by about{' '}
              {dateTime(new Date(openedAt + DEFAULT_REPAIR_HOURS[severity] * 3_600_000))}. The exact deadline is set when the ticket is
              saved.
            </p>
          )}

          <div className="mt-8 flex flex-wrap gap-3">
            <button type="submit" disabled={saving} className={BUTTON_PRIMARY}>
              {saving ? 'Opening…' : 'Open ticket'}
            </button>
            <a href="/maintenance" className={BUTTON_SECONDARY}>
              Cancel
            </a>
          </div>
          {error && <Banner tone="error">{error}</Banner>}
        </form>
      )}
    </AdminLayout>
  )
}
