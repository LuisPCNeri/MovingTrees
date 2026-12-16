import { useCallback, useState } from 'react'
import { Field, Select } from './form'
import { CELL } from './Table'
import { TableCard } from './TableCard'
import { listTelemetry, TELEMETRY_LABELS, type TelemetryItem } from '../api/telemetry'
import { date } from '../format'

const HOUR = 60 * 60 * 1000
const RANGES = { '1': 'Last hour', '24': 'Last 24 hours', '168': 'Last 7 days', '720': 'Last 30 days' }
type Range = keyof typeof RANGES

const at = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
const percent = (n: unknown) => `${Math.round(Number(n))}%`

/** What one event says, e.g. "64%" or "Locked". */
function details(type: TelemetryItem['type'], data: Record<string, unknown>) {
  if (type === 'BATTERY') return percent(data.battery_level)
  if (type === 'LOCK') return data.locked ? 'Locked' : 'Unlocked'
  if (type === 'GPS')
    return `${Number(data.latitude).toFixed(5)}, ${Number(data.longitude).toFixed(5)} · ${data.moving ? 'moving' : 'parked'}`
  if (type === 'FAULT') return `${String(data.fault_type).replaceAll('_', ' ')} · ${String(data.severity).toLowerCase()}`
  return '—'
}

/** A bucket: how many events, and for battery the average with its lowest and highest. */
function summary(item: TelemetryItem) {
  const events = `${item.eventCount} ${item.eventCount === 1 ? 'event' : 'events'}`
  if (item.averageBatteryLevel === null) return events
  return `${events} · average ${percent(item.averageBatteryLevel)} (${percent(item.minimumBatteryLevel)}–${percent(item.maximumBatteryLevel)})`
}

/** Battery and other telemetry events of a vehicle over a chosen time range, newest first. */
export function VehicleTelemetry({ vehicleId }: { vehicleId: number }) {
  const [range, setRange] = useState<Range>('24')
  // the range is fixed when it is chosen, so paging stays on the same period
  const [to, setTo] = useState(() => new Date())
  const [page, setPage] = useState(0)
  const load = useCallback(
    (signal: AbortSignal) => listTelemetry(vehicleId, { from: new Date(to.getTime() - Number(range) * HOUR), to, page }, signal),
    [vehicleId, range, to, page],
  )

  return (
    <>
      <div className="mt-4 max-w-xs">
        <Field label="Time range">
          <Select
            options={Object.entries(RANGES)}
            value={range}
            onChange={(e) => {
              setRange(e.target.value as Range)
              setTo(new Date())
              setPage(0)
            }}
          />
        </Field>
      </div>
      <TableCard
        title="Telemetry"
        columns={['When', 'Event', 'Details']}
        load={load}
        empty="No telemetry in this period."
        onPage={setPage}
        row={(item) => {
          const when = new Date((item.eventTime ?? item.bucketStart)!)
          return (
            <tr key={`${item.type}-${item.id ?? item.bucketStart}`} className="border-b border-line/50 last:border-0 hover:bg-mint/15">
              <td className={`${CELL} tabular-nums`}>
                {item.bucketStart && 'From '}
                {date.format(when)} · {at.format(when)}
              </td>
              <td className={CELL}>{TELEMETRY_LABELS[item.type]}</td>
              <td className={CELL}>{item.bucketStart ? summary(item) : details(item.type, item.payload ?? {})}</td>
            </tr>
          )
        }}
      />
    </>
  )
}
