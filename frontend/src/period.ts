export interface Period {
  fromDay: string
  toDay: string
}

/** Local midnight of a yyyy-mm-dd day as an ISO instant, `days` later. */
function startOf(day: string, days = 0) {
  const d = new Date(`${day}T00:00`)
  d.setDate(d.getDate() + days)
  return d.toISOString()
}

/**
 * The chosen days as API bounds: `from` inclusive, `to` exclusive at the next midnight so the whole last day counts.
 * `invalid` when the period ends before it starts.
 */
export function periodBounds({ fromDay, toDay }: Period) {
  return {
    from: fromDay && startOf(fromDay),
    to: toDay && startOf(toDay, 1),
    invalid: !!fromDay && !!toDay && fromDay > toDay,
  }
}
