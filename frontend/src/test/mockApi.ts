import { vi } from 'vitest'
import { UNREAD_COUNT } from '../api/notifications'

export const TEAMS = [
  { id: 3, name: 'Pruning · Central' },
  { id: 4, name: 'Cleaning · Botânico' },
]

type Reply = [status: number, body: unknown]
type Respond = (url: string, init?: RequestInit) => Reply | Promise<Response>

const BELL = `/api${UNREAD_COUNT}`

/** Stubs fetch: GET /api/teams always answers TEAMS, the header bell's count answers `unread()`, every other call goes to `respond`. */
export function mockApi(respond: Respond, unread: () => number = () => 0) {
  const fetch = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/teams') return Promise.resolve(Response.json(TEAMS))
    const reply = respond(url, init)
    return Array.isArray(reply) ? Promise.resolve(Response.json(reply[1], { status: reply[0] })) : reply
  })
  // the bell's count stays out of `fetch.mock.calls`, so tests only see the page's own requests
  vi.stubGlobal('fetch', (url: string, init?: RequestInit) =>
    url === BELL
      ? Promise.resolve(Response.json({ content: [], page: 0, size: 1, totalElements: unread(), totalPages: 1 }))
      : fetch(url, init),
  )
  return fetch
}

/** Answers calls with these replies, in order. */
export const inOrder = (...replies: Reply[]): Respond => {
  let next = 0
  return () => replies[next++]
}

/** The fetch calls the test cares about, without the teams lookup. */
export const apiCalls = (fetch: ReturnType<typeof mockApi>) => fetch.mock.calls.filter(([url]) => url !== '/api/teams')
