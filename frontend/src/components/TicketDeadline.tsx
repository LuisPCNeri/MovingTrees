import type { DeadlineState } from '../api/tickets'

export function DeadlineTag({ state }: { state: DeadlineState }) {
  if (state === 'overdue') return <span className="ml-2 rounded-md bg-red-100 px-2 py-0.5 text-xs font-semibold text-red-800">Overdue</span>
  if (state === 'soon')
    return <span className="ml-2 rounded-md bg-amber-100 px-2 py-0.5 text-xs font-semibold text-amber-800">Due soon</span>
  return null
}
