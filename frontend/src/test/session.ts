import type { Profile } from '../api/auth'
import type { Role } from '../api/users'

/** A GET /auth/me reply for a signed-in user with this role. */
export const profile = (role: Role): Profile => ({
  id: 7,
  name: 'Paulo Reis',
  username: 'paulo@cm-aveiro.pt',
  role,
  status: 'ACTIVE',
  municipalityId: 1,
  teamId: 3,
  permissions: [],
})
