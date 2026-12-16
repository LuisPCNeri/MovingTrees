/** "Parent / Current" trail under a detail page's title. */
export function Breadcrumb({ href, parent, current }: { href: string; parent: string; current: string }) {
  return (
    <nav aria-label="Breadcrumb" className="mt-3 flex items-center gap-2 text-xs font-medium text-slate-500">
      <a href={href} className="rounded transition-colors hover:text-brand">
        {parent}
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

/** Label/value pairs of a detail card, two per row on wider screens. */
export function DetailList({ items }: { items: [term: string, value: string][] }) {
  return (
    <dl className="mt-5 grid gap-x-4 gap-y-5 text-sm sm:grid-cols-2">
      {items.map(([term, value]) => (
        <div
          key={term}
          className="group rounded-xl border border-transparent px-1 py-0.5 transition-colors hover:border-line/60 hover:bg-canvas/35"
        >
          <dt className="text-[0.68rem] font-bold tracking-[0.12em] text-slate-600 uppercase">{term}</dt>
          <dd className="mt-1.5 font-semibold text-ink">{value}</dd>
        </div>
      ))}
    </dl>
  )
}
