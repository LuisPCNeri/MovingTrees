import { useRef } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner, Field, NotSaved } from '../../components/form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY, FIELD } from '../../components/styles'
import { useFormErrors } from '../../components/useFormErrors'
import { createHub, type HubFields } from '../../api/hubs'

// keyed by the backend request fields, so server field errors land on the same inputs
type Errors = Partial<Record<keyof HubFields, string>>

/** The coordinate as a number, or null when it is empty, not a number or outside ±limit. */
function coordinate(value: FormDataEntryValue | null, limit: number) {
  const text = String(value ?? '').trim()
  const n = Number(text)
  return text && Number.isFinite(n) && Math.abs(n) <= limit ? n : null
}

function validate(form: FormData): Errors {
  const errors: Errors = {}
  if (!String(form.get('name')).trim()) errors.name = 'Enter the hub name.'
  if (coordinate(form.get('latitude'), 90) === null) errors.latitude = 'Enter a latitude between -90 and 90.'
  if (coordinate(form.get('longitude'), 180) === null) errors.longitude = 'Enter a longitude between -180 and 180.'
  return errors
}

export function NewHubPage() {
  const { errors, error, saving, onSubmit, clearError } = useFormErrors(validate, ['name', 'A hub with this name already exists.'])
  const form = useRef<HTMLFormElement>(null)

  const save = onSubmit(async (data) => {
    await createHub({
      name: String(data.get('name')).trim(),
      latitude: coordinate(data.get('latitude'), 90)!,
      longitude: coordinate(data.get('longitude'), 180)!,
      greenSpace: data.get('greenSpace') === 'on',
    })
    location.assign('/hubs')
  })

  const correct = () => form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  const messages = Object.values(errors)
  const input = (name: keyof HubFields) => ({ name, 'aria-invalid': !!errors[name], className: `px-3 ${FIELD}` })

  return (
    <AdminLayout active="Hubs" breadcrumb="Municipality / Hubs">
      <h1 className="text-3xl font-bold tracking-tight">Register hub</h1>
      <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
        <a href="/hubs" className="hover:text-brand hover:underline">
          Hubs
        </a>
        <span aria-hidden> / </span>
        <span aria-current="page">New hub</span>
      </nav>

      <div className="mt-6 grid max-w-5xl items-start gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
        <form
          ref={form}
          onSubmit={save}
          onChange={clearError}
          noValidate
          aria-labelledby="hub-form"
          className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6"
        >
          <h2 id="hub-form" className="text-lg font-semibold">
            Hub details
          </h2>
          {error && <Banner tone="error">{error}</Banner>}

          <div className="mt-5 grid gap-x-4 gap-y-5 sm:grid-cols-2">
            <Field label="Name" required error={errors.name} hint="Must be unique in the municipality." wide>
              <input {...input('name')} maxLength={100} autoComplete="off" />
            </Field>
            <Field label="Latitude" required error={errors.latitude} hint="Decimal degrees, e.g. 40.6405">
              <input {...input('latitude')} inputMode="decimal" autoComplete="off" />
            </Field>
            <Field label="Longitude" required error={errors.longitude} hint="Decimal degrees, e.g. -8.6538">
              <input {...input('longitude')} inputMode="decimal" autoComplete="off" />
            </Field>
            <label className="flex items-center gap-2 text-sm text-slate-700 sm:col-span-2">
              <input type="checkbox" name="greenSpace" className="size-4 accent-brand" />
              The hub is in a green space, such as a park or garden
            </label>
          </div>

          <p className="mt-6 text-xs text-slate-600">* Required fields.</p>

          <div className="mt-8 flex flex-wrap gap-3">
            <button type="submit" disabled={saving} className={BUTTON_PRIMARY}>
              {saving ? 'Saving…' : 'Save hub'}
            </button>
            <a href="/hubs" className={BUTTON_SECONDARY}>
              Cancel
            </a>
          </div>
        </form>

        {messages.length > 0 && <NotSaved title="Hub not saved" messages={messages} onCorrect={correct} />}
      </div>
    </AdminLayout>
  )
}
