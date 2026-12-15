import { useState } from 'react'
import { LogOut } from 'lucide-react'
import { navigate } from '../nav'
import { logOut } from '../api/auth'
import type { ApiError } from '../api/users'

/** Ends the session and returns to sign in; if the backend can't be reached the session may still be open, so it stays. */
export function SignOutButton({
  label = 'Sign out',
  className,
  errorClassName,
}: {
  label?: string
  className: string
  errorClassName: string
}) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function signOut() {
    setBusy(true)
    setError(null)
    try {
      await logOut()
      navigate('/')
    } catch (err) {
      // 401: the session had already ended, which is what signing out wants anyway
      if ((err as ApiError).status === 401) navigate('/')
      else setError(`Could not sign out: ${(err as ApiError).message}`)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <button type="button" disabled={busy} onClick={() => void signOut()} className={className}>
        <LogOut className="size-3.5" aria-hidden />
        {busy ? 'Signing out…' : label}
      </button>
      {error && (
        <p role="alert" className={errorClassName}>
          {error}
        </p>
      )}
    </>
  )
}
