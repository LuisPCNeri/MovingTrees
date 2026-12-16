import { ChevronRight, type LucideIcon } from 'lucide-react'

/** A counter card that toggles a filter on the list below it. */
export function StatButton(props: { label: string; value?: number; icon: LucideIcon; pressed: boolean; onClick: () => void }) {
  const Icon = props.icon
  return (
    <button
      type="button"
      aria-pressed={props.pressed}
      onClick={props.onClick}
      className={`card card-hover group relative overflow-hidden p-5 text-left ${
        props.pressed ? 'border-brand/55! bg-gradient-to-br from-paper to-mint/35 ring-2 ring-brand/15' : 'hover:border-brand/30!'
      }`}
    >
      <span
        aria-hidden
        className={`absolute inset-x-0 top-0 h-0.5 transition-opacity ${props.pressed ? 'bg-gold opacity-100' : 'bg-brand/30 opacity-0 group-hover:opacity-100'}`}
      />
      <span className="flex items-center justify-between gap-2 text-[0.7rem] font-bold tracking-[0.08em] text-slate-600 uppercase">
        {props.label}
        <span className="grid size-8 place-items-center rounded-full border border-line/80 bg-canvas/60 text-brand transition-colors group-hover:border-brand/30 group-hover:bg-mint/40">
          <Icon className="size-4" aria-hidden />
        </span>
      </span>
      <span className="mt-4 flex items-end justify-between">
        <span className="font-display text-4xl leading-none font-semibold tracking-tight text-forest tabular-nums">
          {props.value ?? '—'}
        </span>
        <span className="mb-1 flex items-center text-brand" aria-hidden>
          <span className="h-px w-10 bg-current" />
          <ChevronRight className="-ml-1.5 size-3.5 transition-transform duration-300 group-hover:translate-x-1" strokeWidth={1.5} />
        </span>
      </span>
    </button>
  )
}
