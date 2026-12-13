import type { DeadlineState } from '../api/tickets'

const TAG = 'ml-2 rounded-md px-2 py-0.5 text-xs font-semibold'

export function DeadlineTag({ state }: { state: DeadlineState }) {
  if (state === 'overdue') return <span className={`${TAG} bg-red-100 text-red-800`}>Overdue</span>
  if (state === 'soon') return <span className={`${TAG} bg-amber-100 text-amber-800`}>Due soon</span>
  return null
}

const SOURCES: Record<string, [label: string, colors: string]> = {
  TELEMETRY: ['Automatic', 'bg-violet-100 text-violet-800'],
  FIELD_REPORT: ['Field report', 'bg-blue-100 text-blue-800'],
}

/** Where the ticket came from: opened by a telemetry fault (automatic) or reported from the field; manual tickets get no tag. */
export function SourceTag({ source }: { source: string }) {
  const tag = SOURCES[source]
  return tag ? <span className={`${TAG} ${tag[1]}`}>{tag[0]}</span> : null
}
