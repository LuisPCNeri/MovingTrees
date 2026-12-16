// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../test/mockApi'
import { ForbiddenPage } from './ForbiddenPage'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  history.replaceState(null, '', '/')
})

describe('ForbiddenPage', () => {
  it('says access is restricted without naming what was refused', () => {
    render(<ForbiddenPage />)

    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Access restricted')
    expect(screen.getByText("Your account can't open this page, or your session has ended.")).toBeTruthy()
  })

  // the sign-out outcomes (401, failures) are covered with the sidebar button in AdminLayout.test.tsx
  it('ends the session before offering another account', async () => {
    history.replaceState(null, '', '/forbidden')
    const fetch = mockApi(() => Promise.resolve(new Response(null, { status: 204 })))
    render(<ForbiddenPage />)

    await userEvent.click(screen.getByRole('button', { name: 'Sign in with another account' }))

    await waitFor(() => expect(location.pathname).toBe('/'))
    expect(fetch).toHaveBeenCalledWith('/api/auth/logout', { method: 'POST' })
  })
})
