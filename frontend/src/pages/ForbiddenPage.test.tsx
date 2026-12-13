// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { ForbiddenPage } from './ForbiddenPage'

afterEach(cleanup)

describe('ForbiddenPage', () => {
  it('says access is restricted without naming what was refused', () => {
    render(<ForbiddenPage />)

    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Access restricted')
    expect(screen.getByText("Your account can't open this page, or your session has ended.")).toBeTruthy()
  })

  it('links back to the sign-in home page', () => {
    render(<ForbiddenPage />)

    expect(screen.getByRole('link', { name: 'Sign in with another account' }).getAttribute('href')).toBe('/')
  })
})
