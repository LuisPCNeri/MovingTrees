import { json, request, type Role, type Status } from './users'

// Mirrors the POST /auth/login reply (the session cookie comes with it)
export interface Session {
  id: number
  name: string
  role: Role
}

// Mirrors the GET /auth/me reply for the current session
export interface Profile extends Session {
  username: string
  status: Status
  municipalityId: number
  teamId: number
  permissions: string[]
}

export function currentSession(signal?: AbortSignal): Promise<Profile> {
  return request('/auth/me', { signal })
}

/** Ends the session on the backend; a 401 means it had already ended. */
export function logOut(): Promise<void> {
  return request('/auth/logout', { method: 'POST' })
}

export function logIn(username: string, password: string): Promise<Session> {
  return request('/auth/login', json('POST', { username, password }))
}

/** Where each role starts; roles without pages here yet have none. */
export const HOME: Partial<Record<Role, string>> = {
  MUNICIPAL_ADMINISTRATOR: '/admin/users',
  FLEET_OPERATOR: '/fleet/dashboard',
  FIELD_WORKER: '/vehicles',
  FIELD_TECHNICIAN: '/tech/tickets',
}

const ADMINISTRATOR: Role[] = ['MUNICIPAL_ADMINISTRATOR']
const FLEET_OPERATOR: Role[] = ['FLEET_OPERATOR']
const FIELD_WORKER: Role[] = ['FIELD_WORKER']
const EVERYONE: Role[] = ['MUNICIPAL_ADMINISTRATOR', 'FLEET_OPERATOR', 'FIELD_WORKER', 'FIELD_TECHNICIAN']

/**
 * The roles each page is for, mirroring the backend guards (CallerGuard), so a wrong role
 * is sent to /forbidden before the page asks for data. Paths not listed are left to the backend.
 */
const ROUTE_ROLES: [pattern: RegExp, roles: Role[]][] = [
  [/^\/admin\//, ADMINISTRATOR],
  [/^\/(fleet|hubs)(\/|$)/, FLEET_OPERATOR],
  [/^\/(alerts|maintenance)(\/|$)/, FLEET_OPERATOR],
  [/^\/tech\//, ['FIELD_TECHNICIAN']],
  // the backend also lets operators read a reservation
  [/^\/reservations\/[^/]+$/, ['FIELD_WORKER', 'FLEET_OPERATOR']],
  [/^\/(vehicles|reservations|recommend|trips|report-problem)(\/|$)/, FIELD_WORKER],
  [/^\/notifications$/, EVERYONE],
]

/** The roles allowed on `path`, or undefined for public and unlisted paths. */
export function rolesFor(path: string): Role[] | undefined {
  return ROUTE_ROLES.find(([pattern]) => pattern.test(path))?.[1]
}
