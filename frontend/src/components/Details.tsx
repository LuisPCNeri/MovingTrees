/** "Parent / Current" trail under a detail page's title. */
export function Breadcrumb({ href, parent, current }: { href: string; parent: string; current: string }) {
  return (
    <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
      <a href={href} className="hover:text-brand hover:underline">
        {parent}
      </a>
      <span aria-hidden> / </span>
      <span aria-current="page">{current}</span>
    </nav>
  )
}

/** Label/value pairs of a detail card, two per row on wider screens. */
export function DetailList({ items }: { items: [term: string, value: string][] }) {
  return (
    <dl className="mt-5 grid gap-x-4 gap-y-4 text-sm sm:grid-cols-2">
      {items.map(([term, value]) => (
        <div key={term}>
          <dt className="text-xs text-slate-500">{term}</dt>
          <dd className="mt-1 font-medium text-slate-900">{value}</dd>
        </div>
      ))}
    </dl>
  )
}
