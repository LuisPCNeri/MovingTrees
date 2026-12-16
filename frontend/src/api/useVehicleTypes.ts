import { listVehicleTypes } from './vehicleTypes'
import { useNamedList } from './useNamedList'

/** The caller's municipality vehicle types as select options. */
export const useVehicleTypes = () => useNamedList(listVehicleTypes, 'vehicle types')
