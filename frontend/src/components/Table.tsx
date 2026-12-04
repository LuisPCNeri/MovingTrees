import type { ReactNode } from 'react'

/** Padding shared by header and body cells, so callers' <td>s line up with the headers. */
export const CELL = 'px-5 py-3.5'

/**
 * A striped data table shared by the vehicles and hubs lists, so their markup isn't duplicated.
 * `children` are the body rows (plain `<tr>`s with `CELL` cells); `columns` are the header labels.
 */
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
        {/* stripes are set here rather than on each <tr>, so callers don't need to pass the row index */}
        <tbody className="text-slate-700 [&>tr:nth-child(even)]:bg-[#f7f9f6]">{children}</tbody>
      </table>
    </div>
  )
}
