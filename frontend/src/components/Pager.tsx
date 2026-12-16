import { ChevronLeft, ChevronRight, type LucideIcon } from 'lucide-react'
import type { Page } from '../api/users'

/** "Showing 1–20 of 25" with previous and next page buttons. */
export function Pager({ data, onPage }: { data: Page<unknown>; onPage: (page: number) => void }) {
  const first = data.page * data.size
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line/60 bg-[#f7f2e8]/40 px-5 py-4 text-xs text-slate-500 sm:px-6">
      <span className="font-medium">
        Showing {first + 1}–{first + data.content.length} of {data.totalElements}
      </span>
      <div className="flex items-center gap-2">
        <PageButton label="Previous page" icon={ChevronLeft} disabled={data.page === 0} onClick={() => onPage(data.page - 1)} />
        <span
          aria-current="page"
          className="grid size-8 place-items-center rounded-lg border border-line bg-paper font-bold text-forest shadow-sm"
        >
          {data.page + 1}
        </span>
        <PageButton
          label="Next page"
          icon={ChevronRight}
          disabled={data.page + 1 >= data.totalPages}
          onClick={() => onPage(data.page + 1)}
        />
      </div>
    </div>
  )
}

function PageButton(props: { label: string; icon: LucideIcon; disabled: boolean; onClick: () => void }) {
  const Icon = props.icon
  return (
    <button
      type="button"
      aria-label={props.label}
      disabled={props.disabled}
      onClick={props.onClick}
      className="grid size-8 place-items-center rounded-lg border border-line bg-paper text-forest transition-colors hover:border-brand/40 hover:bg-mint/30 disabled:opacity-30 disabled:hover:border-line disabled:hover:bg-paper"
    >
      <Icon className="size-3.5" />
    </button>
  )
}
