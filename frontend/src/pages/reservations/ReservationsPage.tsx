import { useCallback, useState } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { ConfirmBox } from '../../components/ConfirmBox'
import { Pager } from '../../components/Pager'
import { ReservationSummary } from '../../components/ReservationSummary'
import { Banner, Field, Select } from '../../components/form'
import { BUTTON_DANGER } from '../../components/styles'
import { usePageLoad } from '../../components/usePageLoad'
import {
  RESERVATION_LABELS,
  RESERVATION_OUTCOMES,
  cancelReservation,
  listReservations,
  type Reservation,
  type ReservationStatus,
} from '../../api/reservations'
import { ApiError } from '../../api/users'
import { time } from '../../format'

export function ReservationsPage() {
  const [status, setStatus] = useState<ReservationStatus | ''>('')
  const [page, setPage] = useState(0)
  const load = useCallback((signal: AbortSignal) => listReservations({ status, page }, signal), [status, page])
  const { data, setData, error } = usePageLoad(load)

  // keeps the card in place with its new status instead of reloading the page
  const replace = (updated: Reservation) =>
    setData((d) => d && { ...d, content: d.content.map((r) => (r.id === updated.id ? updated : r)) })

  return (
    <FieldWorkerLayout active="My reservations" breadcrumb="Field worker / My reservations">
      <h1 className="text-3xl font-bold tracking-tight">My reservations</h1>
      <p className="mt-2 text-sm text-slate-600">Everything you need for your next shift.</p>

      <div className="mt-6 max-w-xs">
        <Field label="Status">
          <Select
            options={Object.entries(RESERVATION_LABELS)}
            value={status}
            onChange={(e) => {
              setStatus(e.target.value as ReservationStatus | '')
              setPage(0)
            }}
          >
            <option value="">All statuses</option>
          </Select>
        </Field>
      </div>

      {error ? (
        <Banner tone="error">{error}</Banner>
      ) : !data ? (
        <p className="mt-6 text-sm text-slate-500">Loading…</p>
      ) : data.content.length === 0 ? (
        <p className="mt-6 text-sm text-slate-500">{status ? 'No reservations with this status.' : 'You have no reservations yet.'}</p>
      ) : (
        <>
          <ul className="mt-6 grid gap-4 lg:grid-cols-2">
            {data.content.map((r) => (
              <li key={r.id}>
                <ReservationCard reservation={r} onCancelled={replace} />
              </li>
            ))}
          </ul>
          <Pager data={data} onPage={setPage} />
        </>
      )}
    </FieldWorkerLayout>
  )
}

function ReservationCard({ reservation: r, onCancelled }: { reservation: Reservation; onCancelled: (r: Reservation) => void }) {
  const [confirming, setConfirming] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const cancel = () => {
    setConfirming(false)
    cancelReservation(r.id)
      .then(onCancelled)
      .catch((e: Error) =>
        setError(
          e instanceof ApiError && e.status === 409
            ? 'This reservation can no longer be cancelled: the trip already started or ended.'
            : e.message,
        ),
      )
  }

  return (
    <article aria-labelledby={`reservation-${r.id}`} className="h-full rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6">
      <ReservationSummary reservation={r} headingId={`reservation-${r.id}`} />
      <p className="mt-4 text-sm text-slate-600">
        {r.status === 'CONFIRMED'
          ? `Collect by ${time.format(new Date(r.pickupDeadline))} to keep this reservation.`
          : RESERVATION_OUTCOMES[r.status]}
      </p>

      {error && <Banner tone="error">{error}</Banner>}

      <div className="mt-5 flex flex-wrap items-center gap-4">
        <a href={`/reservations/${r.id}`} className="text-sm font-semibold text-brand hover:underline">
          View details
        </a>
        {r.status === 'CONFIRMED' && !confirming && (
          <button
            type="button"
            onClick={() => setConfirming(true)}
            className={`${BUTTON_DANGER} border border-red-300 text-red-700 hover:bg-red-50`}
          >
            Cancel reservation
          </button>
        )}
      </div>

      {confirming && (
        <ConfirmBox confirmLabel="Yes, cancel it" onConfirm={cancel} onCancel={() => setConfirming(false)}>
          Cancel the reservation of {r.vehicleName} · {r.vehicleCode}? The vehicle becomes free for others.
        </ConfirmBox>
      )}
    </article>
  )
}
