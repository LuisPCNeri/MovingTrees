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
    <div role="tablist" aria-label={label} className="mt-4 flex gap-1 overflow-x-auto border-b border-line/80">
      {(Object.entries(tabs) as [K, string][]).map(([key, name]) => {
        const current = value === key
        return (
          <button
            key={key}
            type="button"
            role="tab"
            id={`tab-${key}`}
            aria-selected={current}
            aria-controls={`panel-${key}`}
            onClick={() => onChange(key)}
            className={`relative -mb-px shrink-0 border-b-2 px-4 py-2.5 text-sm font-semibold transition-colors ${
              current ? 'border-gold text-forest' : 'border-transparent text-slate-500 hover:text-forest'
            }`}
          >
            {name}
            {current && (
              <span
                aria-hidden
                className="absolute inset-x-3 -bottom-px h-0.5 rounded-full bg-gold shadow-[0_0_10px_rgb(183_138_69/0.6)]"
              />
            )}
          </button>
        )
      })}
    </div>
  )
}
