import { ChevronRight, type LucideIcon } from 'lucide-react'

/** A counter card that toggles a filter on the list below it. */
export function StatButton(props: { label: string; value?: number; icon: LucideIcon; pressed: boolean; onClick: () => void }) {
  const Icon = props.icon
  return (
    <button
      type="button"
      aria-pressed={props.pressed}
      onClick={props.onClick}
      className={`rounded-xl border bg-white p-5 text-left shadow-sm transition-colors hover:border-brand/50 ${
        props.pressed ? 'border-brand ring-2 ring-brand/15' : 'border-slate-200'
      }`}
    >
      <span className="flex items-center justify-between text-xs text-slate-700">
        {props.label}
        <Icon className="size-4 text-brand" aria-hidden />
      </span>
      <span className="mt-4 flex items-end justify-between">
        <span className="text-3xl font-semibold">{props.value ?? '—'}</span>
        <span className="mb-2 flex items-center text-brand" aria-hidden>
          <span className="h-px w-12 bg-current" />
          <ChevronRight className="-ml-2 size-3" strokeWidth={1.5} />
        </span>
      </span>
    </button>
  )
}
