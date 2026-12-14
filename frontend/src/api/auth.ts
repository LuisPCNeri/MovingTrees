import { json, request, type Role } from './users'

// Mirrors the POST /auth/login reply (the session cookie comes with it)
export interface Session {
  id: number
  name: string
  role: Role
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
