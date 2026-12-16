import { useState, type FormEvent } from 'react'
import { FieldWorkerLayout } from '../../components/AdminLayout'
import { DetailList } from '../../components/Details'
import { Banner, Field, Select } from '../../components/form'
import { BUTTON_PRIMARY } from '../../components/styles'
import { useLoad } from '../../components/useLoad'
import { useNow } from '../../components/useNow'
import { useHubs } from '../../api/hubs'
import { endTrip, listActiveTrips, type Trip, type TripDetails } from '../../api/trips'
import type { ApiError } from '../../api/users'
import { clock, dateTime, duration, time } from '../../format'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

export function ActiveTripPage() {
  const { data, error } = useLoad(listActiveTrips)
  const [ended, setEnded] = useState<TripDetails & { hubName: string }>()
  const trip = data?.content[0]

  let body
  if (ended) body = <TripEnded trip={ended} />
  else if (trip) body = <ActiveTrip trip={trip} onEnded={setEnded} />
  else
    body = (
      <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
        {error?.message ?? (data ? 'You have no trip in progress. Start one from a confirmed reservation.' : 'Loading…')}
      </p>
    )

  return (
    <FieldWorkerLayout active="Active trip" breadcrumb="Field worker / Active trip">
      <h1 className="text-3xl font-bold tracking-tight">Active trip</h1>
      {body}
    </FieldWorkerLayout>
  )
}

function ActiveTrip({ trip, onEnded }: { trip: Trip; onEnded: (t: TripDetails & { hubName: string }) => void }) {
  const now = useNow()
  const hubs = useHubs()
  const [hubError, setHubError] = useState<string>()
  const [rejection, setRejection] = useState<string | null>(null)
  const [ending, setEnding] = useState(false)

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const hubId = Number(new FormData(e.currentTarget).get('hubId'))
    setRejection(null)
    setHubError(hubId ? undefined : 'Choose the hub where you leave the vehicle.')
    if (!hubId) return
    const hubName = hubs.list?.find((h) => h.id === hubId)?.name ?? ''
    setEnding(true)
    try {
      onEnded({ ...(await endTrip(trip.id, hubId)), hubName })
    } catch (err) {
      // 404 = the hub is not one of the caller's municipality, so the vehicle can't be left there
      setRejection((err as ApiError).status === 404 ? `${hubName} is not an authorized hub.` : (err as Error).message)
      setEnding(false)
    }
  }

  const elapsed = Math.max(0, Math.floor((now - Date.parse(trip.startAt)) / 1000))

  return (
    <article aria-labelledby="vehicle" className={CARD}>
      <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">{trip.vehicleCode}</p>
      <h2 id="vehicle" className="mt-2 text-xl font-semibold">
        {trip.vehicleName}
      </h2>
      <p role="timer" aria-label="Trip duration" className="mt-4 text-3xl font-semibold tabular-nums">
        {clock(elapsed)}
      </p>
      <DetailList
        items={[
          ['Origin hub', trip.hubName],
          ['Started at', dateTime(trip.startAt)],
        ]}
      />

      <form onSubmit={(e) => void onSubmit(e)} noValidate aria-label="End trip" className="mt-6 border-t border-slate-200 pt-5">
        <div className="grid items-start gap-4 sm:grid-cols-[1fr_auto]">
          <Field label="Destination hub" error={hubError ?? hubs.error}>
            <Select name="hubId" options={hubs.options} aria-invalid={!!hubError} defaultValue="">
              <option value="" disabled>
                Choose a hub
              </option>
            </Select>
          </Field>
          <button type="submit" disabled={ending} className={`sm:mt-5.5 ${BUTTON_PRIMARY} h-11`}>
            {ending ? 'Ending…' : 'End trip'}
          </button>
        </div>
        {rejection && <Banner tone="error">Trip not ended: {rejection}</Banner>}
      </form>
    </article>
  )
}

function TripEnded({ trip }: { trip: TripDetails & { hubName: string } }) {
  return (
    <article aria-labelledby="ended" className={CARD}>
      <h2 id="ended" className="text-xl font-semibold">
        Trip ended
      </h2>
      <Banner tone="success">The vehicle was left at {trip.hubName}.</Banner>
      <DetailList
        items={[
          ['Destination hub', trip.hubName],
          ['Ended at', trip.endedAt ? time.format(new Date(trip.endedAt)) : '—'],
          ['Duration', duration(Math.round(trip.durationSeconds / 60))],
          ['Distance', trip.distanceKm === null ? 'Not recorded' : `${trip.distanceKm} km`],
        ]}
      />
    </article>
  )
}
