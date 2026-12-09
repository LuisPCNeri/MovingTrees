/** A row of tabs; each tab controls the panel with id `panel-<key>`, labelled by `tab-<key>`. */
export function Tabs<K extends string>({
  label,
  tabs,
  value,
  onChange,
}: {
  label: string
  tabs: Record<K, string>
  value: K
  onChange: (tab: K) => void
}) {
  return (
    <div role="tablist" aria-label={label} className="mt-4 flex gap-1 border-b border-slate-200">
      {(Object.entries(tabs) as [K, string][]).map(([key, name]) => (
        <button
          key={key}
          type="button"
          role="tab"
          id={`tab-${key}`}
          aria-selected={value === key}
          aria-controls={`panel-${key}`}
          onClick={() => onChange(key)}
          className={`-mb-px border-b-2 px-3 py-2 text-sm ${
            value === key ? 'border-brand font-semibold text-forest' : 'border-transparent text-slate-600 hover:text-slate-900'
          }`}
        >
          {name}
        </button>
      ))}
    </div>
  )
}
