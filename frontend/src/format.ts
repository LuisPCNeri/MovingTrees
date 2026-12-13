export const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
export const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' })
export const dateTime = (d: string | Date) => `${date.format(new Date(d))} · ${time.format(new Date(d))}`

export const euros = (cents: number) => new Intl.NumberFormat('en-GB', { style: 'currency', currency: 'EUR' }).format(cents / 100)
/** An amount the API sends in EUR, e.g. 12.5 → €12.50 */
export const money = (eur: number) => euros(Math.round(eur * 100))

/** 270 → "4 h 30 min" */
export const duration = (minutes: number) =>
  [Math.floor(minutes / 60) && `${Math.floor(minutes / 60)} h`, minutes % 60 && `${minutes % 60} min`].filter(Boolean).join(' ') || '0 min'

const pad = (n: number) => String(n).padStart(2, '0')
/** 3725 → "1:02:05", 65 → "01:05" */
export const clock = (seconds: number) =>
  `${Math.floor(seconds / 3600) ? `${Math.floor(seconds / 3600)}:` : ''}${pad(Math.floor((seconds % 3600) / 60))}:${pad(seconds % 60)}`
