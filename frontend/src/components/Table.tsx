import type { ReactNode } from 'react'

export const CELL = 'px-5 py-3.5'

/** A striped data table; `children` are the body rows. */
export function Table({ columns, children }: { columns: string[]; children: ReactNode }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-left text-xs">
        <thead className="bg-slate-50 text-slate-600">
          <tr>
            {columns.map((c) => (
              <th key={c} className={`${CELL} font-medium`}>
                {c}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="text-slate-700 [&>tr:nth-child(even)]:bg-[#f7f9f6]">{children}</tbody>
      </table>
    </div>
  )
}
