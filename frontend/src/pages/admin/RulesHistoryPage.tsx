import { useCallback } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb } from '../../components/Details'
import { useLoad } from '../../components/useLoad'
import { dateTime } from '../../format'
import { useTeams } from '../../api/useTeams'
import { useVehicleTypes } from '../../api/useVehicleTypes'
import { listRulesHistory, restrictedPairs, RULE_FIELDS, type MunicipalRules } from '../../api/rules'

const CARD = 'mt-6 max-w-3xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const CHANGED = 'rounded-md bg-amber-50 px-2 py-1 ring-1 ring-amber-200'
const TAG = 'ml-2 rounded-md px-2 py-0.5 text-xs font-semibold'

export function RulesHistoryPage() {
  const { data, error } = useLoad(useCallback((signal: AbortSignal) => listRulesHistory(signal), []))
  // names for the restricted "teamId:typeId" pairs, loaded once for every version
  const teams = useTeams()
  const types = useVehicleTypes()
  const pairName = (pair: string) => {
    const [teamId, typeId] = pair.split(':').map(Number)
    return `${types.list?.find((t) => t.id === typeId)?.name ?? `Type #${typeId}`} for ${teams.nameOf(teamId)}`
  }

  return (
    <AdminLayout active="Rules and rates" breadcrumb="Municipality / Rules and rates / History">
      <h1 className="text-3xl font-bold tracking-tight">Rules history</h1>
      <Breadcrumb href="/admin/rules" parent="Rules and rates" current="History" />
      <p className="mt-3 text-sm text-slate-600">Newest version first. Values that changed from the version before are highlighted.</p>

      {!data ? (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {error?.message ?? 'Loading…'}
        </p>
      ) : data.length === 0 ? (
        <p className={`${CARD} text-sm text-slate-600`}>No rules have been saved for your municipality yet.</p>
      ) : (
        <ol aria-label="Rules versions">
          {data.map((rules, i) => (
            // newest first, so the version before this one is the next in the list
            <Version key={rules.id} rules={rules} previous={data[i + 1]} current={i === 0} pairName={pairName} />
          ))}
        </ol>
      )}
    </AdminLayout>
  )
}

function Version({
  rules,
  previous,
  current,
  pairName,
}: {
  rules: MunicipalRules
  previous?: MunicipalRules
  current: boolean
  pairName: (pair: string) => string
}) {
  const pairs = restrictedPairs(rules)
  const before = previous ? restrictedPairs(previous) : pairs
  const removed = [...before].filter((p) => !pairs.has(p))
  const changes =
    RULE_FIELDS.filter(([key]) => previous && previous[key] !== rules[key]).length +
    removed.length +
    [...pairs].filter((p) => !before.has(p)).length

  return (
    <li aria-labelledby={`v${rules.id}`} className={CARD}>
      <h2 id={`v${rules.id}`} className="text-lg font-semibold">
        Version {rules.version}
        {current && <span className={`${TAG} bg-green-100 text-green-800`}>In force</span>}
      </h2>
      <p className="mt-1 text-sm text-slate-600">
        From {dateTime(rules.effectiveAt)}
        {previous ? ` · ${changes === 1 ? '1 change' : `${changes} changes`}` : ' · first version'}
      </p>

      <dl className="mt-4 grid gap-2 text-sm sm:grid-cols-2">
        {RULE_FIELDS.map(([key, label, show]) => {
          const changed = previous && previous[key] !== rules[key]
          return (
            <div key={key} className={changed ? CHANGED : 'px-2 py-1'}>
              <dt className="text-xs text-slate-500">{label}</dt>
              <dd className="font-medium text-slate-900">
                {show(rules[key])}
                {changed && <span className="ml-2 text-xs font-normal text-amber-800">was {show(previous[key])}</span>}
              </dd>
            </div>
          )
        })}
      </dl>

      <h3 className="mt-4 text-xs text-slate-500">Restricted vehicle types</h3>
      {pairs.size === 0 && removed.length === 0 ? (
        <p className="mt-1 px-2 text-sm text-slate-700">None</p>
      ) : (
        <ul className="mt-1 flex flex-wrap gap-2 text-sm">
          {[...pairs].map((pair) =>
            before.has(pair) ? (
              <li key={pair} className="px-2 py-1">
                {pairName(pair)}
              </li>
            ) : (
              <li key={pair} className={CHANGED}>
                {pairName(pair)}
                <span className="ml-2 text-xs text-amber-800">added</span>
              </li>
            ),
          )}
          {removed.map((pair) => (
            <li key={pair} className={`${CHANGED} text-slate-500`}>
              <del>{pairName(pair)}</del>
              <span className="ml-2 text-xs text-amber-800">removed</span>
            </li>
          ))}
        </ul>
      )}
    </li>
  )
}
