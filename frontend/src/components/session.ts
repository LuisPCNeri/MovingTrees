import { createContext } from 'react'
import type { Profile } from '../api/auth'

/** The signed-in user, once App has read it; null while unknown (loading, or the session could not be read). */
export const SessionContext = createContext<Profile | null>(null)
