import type { ReactNode } from 'react'

export const CELL = 'px-5 py-4 align-middle'

/** A striped data table; `children` are the body rows. */
export function Table({ columns, children }: { columns: string[]; children: ReactNode }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full border-collapse text-left text-xs whitespace-nowrap">
        <thead>
          <tr className="border-y border-line/70 bg-[#f1ece0]/65">
            {columns.map((c) => (
              <th key={c} className={`${CELL} text-[0.66rem] font-extrabold tracking-[0.14em] whitespace-nowrap text-slate-600 uppercase`}>
                {c}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="text-ink/80">{children}</tbody>
      </table>
    </div>
  )
}
