import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { Banner, Field, Select } from '../../components/form'
import { BUTTON_PRIMARY, FIELD } from '../../components/styles'
import { useLoad } from '../../components/useLoad'
import { useHubs } from '../../api/hubs'
import { MAX_DESCRIPTION, MAX_PHOTO_BYTES, PHOTO_TYPES, reportProblem } from '../../api/reports'
import type { ApiError } from '../../api/users'
import { listHubVehicles } from '../../api/vehicles'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
type Errors = Partial<Record<'vehicleId' | 'description' | 'photo', string>>

/** Why a photo can't be sent, or undefined when it can. */
function photoProblem(photo: File | null) {
  if (!photo) return undefined
  if (!PHOTO_TYPES.includes(photo.type)) return 'Use a JPEG, PNG or WebP photo.'
  if (photo.size > MAX_PHOTO_BYTES) return 'The photo must be 5 MB or smaller.'
}

export function ReportProblemPage() {
  const hubs = useHubs()
  const [hubId, setHubId] = useState('')
  const [vehicleId, setVehicleId] = useState('')
  const [typedId, setTypedId] = useState('')
  const [description, setDescription] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const [preview, setPreview] = useState<string | null>(null)
  const [errors, setErrors] = useState<Errors>({})
  const [error, setError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const [sent, setSent] = useState<{ id: number; vehicleSerial: string } | null>(null)
  const shownHub = hubId || hubs.options[0]?.[0] || ''

  // a preview URL is released once another photo replaces it or the page closes
  useEffect(() => () => void (preview && URL.revokeObjectURL(preview)), [preview])

  function choosePhoto(file: File | null) {
    setPhoto(file)
    setPreview(file ? URL.createObjectURL(file) : null)
    setErrors({ ...errors, photo: photoProblem(file) })
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    const chosen = Number(typedId.trim() || vehicleId)
    const found: Errors = {}
    if (!Number.isInteger(chosen) || chosen < 1) found.vehicleId = 'Choose the vehicle or enter its ID.'
    if (!description.trim()) found.description = 'Describe the problem.'
    else if (description.length > MAX_DESCRIPTION) found.description = `Keep it to ${MAX_DESCRIPTION} characters.`
    if (photoProblem(photo)) found.photo = photoProblem(photo)
    setErrors(found)
    setError(null)
    if (Object.keys(found).length) {
      document.getElementById(`report-${Object.keys(found)[0]}`)?.focus()
      return
    }
    setSending(true)
    try {
      setSent(await reportProblem({ vehicleId: chosen, description: description.trim(), photo }))
    } catch (err) {
      const fieldErrors = (err as ApiError).fieldErrors ?? {}
      if (Object.keys(fieldErrors).length) setErrors(fieldErrors)
      else setError((err as Error).message)
    } finally {
      setSending(false)
    }
  }

  return (
    <FieldWorkerLayout active="Report a problem" breadcrumb="Field worker / Report a problem">
      <h1 className="text-3xl font-bold tracking-tight">Report a problem</h1>
      <p className="mt-3 text-sm text-slate-600">
        Tell the fleet team what is wrong with a vehicle. A maintenance ticket is opened for it.
      </p>

      {sent ? (
        <div className={CARD}>
          <Banner tone="success">
            Report sent. Ticket #{sent.id} was opened for {sent.vehicleSerial}.
          </Banner>
          <a href="/report-problem" className="mt-5 inline-block text-sm font-semibold text-brand hover:underline">
            Report another problem
          </a>
        </div>
      ) : (
        <form onSubmit={(e) => void onSubmit(e)} noValidate aria-label="Problem report" className={CARD}>
          <div className="grid gap-x-4 gap-y-5 sm:grid-cols-2">
            <Field label="Hub" error={hubs.error}>
              <Select options={hubs.options} value={shownHub} onChange={(e) => (setHubId(e.target.value), setVehicleId(''))} />
            </Field>
            {shownHub && <HubVehicleSelect hubId={shownHub} value={vehicleId} onChange={setVehicleId} invalid={!!errors.vehicleId} />}
            <Field label="Or enter the vehicle ID" hint="The number on the vehicle's label." error={errors.vehicleId} wide>
              <input
                id="report-vehicleId"
                inputMode="numeric"
                value={typedId}
                onChange={(e) => setTypedId(e.target.value)}
                aria-invalid={!!errors.vehicleId}
                className={`px-3 ${FIELD} aria-invalid:border-red-400`}
              />
            </Field>
            <Field label="Description" required error={errors.description} hint={`${description.length}/${MAX_DESCRIPTION}`} wide>
              <textarea
                id="report-description"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                rows={4}
                aria-invalid={!!errors.description}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-normal outline-none focus:border-brand focus:ring-2 focus:ring-brand/20 aria-invalid:border-red-400"
              />
            </Field>
            <Field label="Photo (optional)" hint="JPEG, PNG or WebP, up to 5 MB." error={errors.photo} wide>
              <input
                id="report-photo"
                type="file"
                accept={PHOTO_TYPES.join(',')}
                onChange={(e) => choosePhoto(e.target.files?.[0] ?? null)}
                aria-invalid={!!errors.photo}
                className="block w-full text-sm font-normal"
              />
            </Field>
          </div>
          {preview && !errors.photo && (
            <img src={preview} alt="Photo preview" className="mt-4 max-h-60 rounded-lg border border-slate-200" />
          )}

          <button type="submit" disabled={sending} className={`mt-6 ${BUTTON_PRIMARY}`}>
            {sending ? 'Sending…' : 'Send report'}
          </button>
          {error && <Banner tone="error">{error}</Banner>}
        </form>
      )}
    </FieldWorkerLayout>
  )
}

/** The hub's vehicles a field worker can see (the ones available to book there). */
function HubVehicleSelect({
  hubId,
  value,
  onChange,
  invalid,
}: {
  hubId: string
  value: string
  onChange: (id: string) => void
  invalid: boolean
}) {
  const { data, error } = useLoad(
    useCallback((signal: AbortSignal) => listHubVehicles({ hubId, typeId: '', minLoad: '', minAutonomy: '' }, signal), [hubId]),
  )
  const options: [string, string][] = (data ?? []).map((v) => [String(v.id), `${v.uniqueSerial} · ${v.type.name}`])
  return (
    <Field label="Vehicle" error={error ? 'Could not load the vehicles.' : undefined}>
      <Select options={options} value={value} onChange={(e) => onChange(e.target.value)} aria-invalid={invalid}>
        <option value="">{data && !data.length ? 'No vehicles here' : 'Choose a vehicle'}</option>
      </Select>
    </Field>
  )
}
