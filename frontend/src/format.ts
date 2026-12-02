export const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
export const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' })
export const dateTime = (d: string | Date) => `${date.format(new Date(d))} · ${time.format(new Date(d))}`

export const euros = (cents: number) => new Intl.NumberFormat('en-GB', { style: 'currency', currency: 'EUR' }).format(cents / 100)

/** 270 → "4 h 30 min" */
export const duration = (minutes: number) =>
  [Math.floor(minutes / 60) && `${Math.floor(minutes / 60)} h`, minutes % 60 && `${minutes % 60} min`].filter(Boolean).join(' ') || '0 min'
