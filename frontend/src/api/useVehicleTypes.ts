import { useEffect, useState } from 'react'
import { listVehicleTypes, type VehicleType } from './vehicleTypes'

/** The caller's municipality vehicle types as select options, loaded once per page. */
export function useVehicleTypes() {
  const [types, setTypes] = useState<VehicleType[] | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    const ctrl = new AbortController()
    listVehicleTypes(ctrl.signal)
      .then(setTypes)
      .catch((e: Error) => e.name !== 'AbortError' && setFailed(true))
    return () => ctrl.abort()
  }, [])

  const options: [string, string][] = (types ?? []).map((t) => [String(t.id), t.name])
  return { list: types, options, error: failed ? 'Could not load vehicle types.' : undefined }
}
