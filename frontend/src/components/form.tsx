import type { ComponentProps, ReactNode } from 'react'
import { ChevronDown, CircleAlert, CircleCheck } from 'lucide-react'
import { BUTTON_SECONDARY, FIELD } from './styles'

export function Field(props: { label: string; required?: boolean; error?: string; hint?: string; wide?: boolean; children: ReactNode }) {
  return (
    <label className={`group block text-xs font-semibold tracking-wide text-forest/80 ${props.wide ? 'sm:col-span-2' : ''}`}>
      <span className="mb-1.5 block">
        {props.label}
        {props.required && <span className="text-gold"> *</span>}
      </span>
      {props.children}
      {props.error ? (
        <span className="mt-1.5 flex items-start gap-1.5 font-normal text-red-700">
          <CircleAlert className="mt-px size-3.5 shrink-0" aria-hidden />
          {props.error}
        </span>
      ) : (
        props.hint && <span className="mt-1.5 block font-normal text-slate-500">{props.hint}</span>
      )}
    </label>
  )
}

/** Dropdown with our field styling; children go before the options (e.g. an "All roles" placeholder). */
export function Select({ options, children, className = '', ...props }: ComponentProps<'select'> & { options: [string, string][] }) {
  return (
    <span className="relative block">
      <select {...props} className={`appearance-none pr-9 pl-3 ${FIELD} ${className}`}>
        {children}
        {options.map(([value, label]) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </select>
      <ChevronDown className="pointer-events-none absolute top-1/2 right-3 size-4 -translate-y-1/2 text-slate-600" aria-hidden />
    </span>
  )
}

/** Number input with its unit shown inside on the right; other props go to the <input>. */
export function UnitField({ label, unit, error, ...input }: ComponentProps<'input'> & { label: string; unit: string; error?: string }) {
  return (
    <Field label={label} error={error}>
      <span className="relative block">
        <input
          type="number"
          inputMode="decimal"
          min="0"
          step="any"
          aria-invalid={!!error}
          {...input}
          className={`pr-10 pl-3 ${FIELD} aria-invalid:border-red-400 aria-invalid:bg-red-50`}
        />
        <span className="pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-xs font-semibold text-slate-600">{unit}</span>
      </span>
    </Field>
  )
}

export function Banner({ tone, children }: { tone: 'error' | 'success'; children: ReactNode }) {
  const Icon = tone === 'error' ? CircleAlert : CircleCheck
  return tone === 'error' ? (
    <p
      role="alert"
      className="mt-4 flex items-start gap-2.5 rounded-xl border border-red-200/80 bg-red-50/90 px-4 py-3 text-sm text-red-800"
    >
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden />
      {children}
    </p>
  ) : (
    <p role="status" className="mt-4 flex items-start gap-2.5 rounded-xl border border-brand/20 bg-mint/45 px-4 py-3 text-sm text-forest">
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden />
      {children}
    </p>
  )
}

export function UsersBreadcrumb({ current }: { current: string }) {
  return (
    <nav aria-label="Breadcrumb" className="mt-3 flex items-center gap-2 text-xs font-medium text-slate-500">
      <a href="/admin/users" className="rounded transition-colors hover:text-brand">
        Users
      </a>
      <span aria-hidden className="text-gold">
        /
      </span>
      <span aria-current="page" className="text-forest">
        {current}
      </span>
    </nav>
  )
}

/** Lists the field errors next to a form; "Correct values" calls `onCorrect` to go back to the first one. */
export function NotSaved({ title, messages, onCorrect }: { title: string; messages: string[]; onCorrect: () => void }) {
  return (
    <aside
      role="alert"
      aria-labelledby="not-saved"
      className="relative overflow-hidden rounded-2xl border border-red-200/80 bg-gradient-to-b from-red-50 to-[#fff8f4] p-5 shadow-sm"
    >
      <span aria-hidden className="absolute inset-x-0 top-0 h-0.5 bg-gradient-to-r from-red-400 via-gold to-red-300" />
      <h2 id="not-saved" className="text-lg text-red-900">
        {title}
      </h2>
      <p className="mt-3 text-sm text-slate-500">Fix the highlighted fields:</p>
      <ul className="mt-3 list-inside list-disc space-y-1 text-sm text-red-700">
        {messages.map((m) => (
          <li key={m}>{m}</li>
        ))}
      </ul>
      <button type="button" onClick={onCorrect} className={`mt-5 w-full ${BUTTON_SECONDARY}`}>
        Correct values
      </button>
    </aside>
  )
}
