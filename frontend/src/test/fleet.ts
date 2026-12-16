import { mockApi } from './mockApi'

export const BIKE = {
  id: 1,
  uniqueSerial: 'MT-024',
  status: 'RESERVED',
  active: true,
  hub: { id: 2, name: 'Parque Central' },
  type: { id: 3, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
  municipality: { id: 1, name: 'Aveiro' },
  unavailableReasons: [],
}
export const CARGO = { id: 3, name: 'Urban Cargo 500', batteryCapacity: 500, maxLoad: 80, autonomy: 50, municipalityId: 1 }
export const HUB = { id: 2, name: 'Parque Central', occupancy: 1 }

export const pageOf = (content: unknown[], extra = {}) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
  ...extra,
})

type Reply = [number, unknown]
/** GET /vehicle-types and GET /hubs answer the filter options, every other call goes to `respond`. */
export const mockFleet = (respond: (url: string) => Reply, lists: { types?: Reply; hubs?: Reply } = {}) =>
  mockApi((url) => {
    if (url === '/api/vehicle-types') return lists.types ?? [200, [CARGO]]
    if (url === '/api/hubs') return lists.hubs ?? [200, [HUB]]
    return respond(url)
  })

/** The URLs fetched that start with `prefix`, in order. */
export const callsTo = (fetch: ReturnType<typeof mockFleet>, prefix: string) =>
  fetch.mock.calls.map(([url]) => url).filter((url) => url.startsWith(prefix))
