import { Field } from './form'
import { FIELD } from './styles'
import { periodBounds, type Period } from '../period'

/** From and To date inputs; the To field explains a period that ends before it starts. */
export function PeriodFields({ period, onChange }: { period: Period; onChange: (period: Period) => void }) {
  const { invalid } = periodBounds(period)
  return (
    <>
      <Field label="From">
        <input
          type="date"
          value={period.fromDay}
          onChange={(e) => onChange({ ...period, fromDay: e.target.value })}
          className={`px-3 ${FIELD}`}
        />
      </Field>
      <Field label="To" error={invalid ? 'Choose a date on or after the start.' : undefined}>
        <input
          type="date"
          value={period.toDay}
          min={period.fromDay}
          onChange={(e) => onChange({ ...period, toDay: e.target.value })}
          aria-invalid={invalid}
          className={`px-3 ${FIELD}`}
        />
      </Field>
    </>
  )
}
