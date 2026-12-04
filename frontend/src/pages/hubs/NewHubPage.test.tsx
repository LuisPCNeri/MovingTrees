// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { NewHubPage } from './NewHubPage'

const save = () => userEvent.click(screen.getByRole('button', { name: 'Save hub' }))

async function fill(name: string, latitude: string, longitude: string) {
  if (name) await userEvent.type(screen.getByLabelText(/^Name/), name)
  if (latitude) await userEvent.type(screen.getByLabelText(/^Latitude/), latitude)
  if (longitude) await userEvent.type(screen.getByLabelText(/^Longitude/), longitude)
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('NewHubPage', () => {
  it('flags every empty required field and sends nothing', async () => {
    const fetch = mockApi(() => [201, {}])
    render(<NewHubPage />)
    await fill('   ', '', '')
    await save()

    const summary = within(screen.getByRole('alert'))
    for (const message of ['Enter the hub name.', 'Enter a latitude between -90 and 90.', 'Enter a longitude between -180 and 180.']) {
      expect(summary.getByText(message)).toBeTruthy()
      expect(screen.getAllByText(message)).toHaveLength(2)
    }
    expect(screen.getByLabelText(/^Name/).getAttribute('aria-invalid')).toBe('true')
    expect(fetch).not.toHaveBeenCalled()
  })

  it.each([
    ['91', '0', 'Enter a latitude between -90 and 90.'],
    ['0', '-180.5', 'Enter a longitude between -180 and 180.'],
    ['north', '0', 'Enter a latitude between -90 and 90.'],
  ])('rejects the coordinates %s, %s', async (latitude, longitude, message) => {
    const fetch = mockApi(() => [201, {}])
    render(<NewHubPage />)
    await fill('Parque Central', latitude, longitude)
    await save()

    expect(within(screen.getByRole('alert')).getByRole('listitem').textContent).toBe(message)
    expect(fetch).not.toHaveBeenCalled()
  })

  it('clears the error of a field once it is changed', async () => {
    mockApi(() => [201, {}])
    render(<NewHubPage />)
    await save()

    await userEvent.type(screen.getByLabelText(/^Name/), 'P')

    expect(screen.queryByText('Enter the hub name.')).toBeNull()
    expect(screen.getAllByText('Enter a latitude between -90 and 90.')).toHaveLength(2)
  })

  it('registers the hub and goes back to the list', async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    const fetch = mockApi(() => [201, {}])
    render(<NewHubPage />)
    await fill(' Parque Central ', '40.6405', '-8.6538')
    await userEvent.click(screen.getByLabelText(/green space/))
    await save()

    await vi.waitFor(() => expect(assign).toHaveBeenCalledWith('/hubs'))
    const [url, init] = fetch.mock.calls[0]
    expect(url).toBe('/api/hubs')
    expect(init!.method).toBe('POST')
    expect(JSON.parse(String(init!.body))).toEqual({ name: 'Parque Central', latitude: 40.6405, longitude: -8.6538, greenSpace: true })
  })

  it('names a duplicate hub on the field and in the summary', async () => {
    mockApi(() => [
      409,
      {
        message: 'Hub name already exists in the municipality: Parque Central',
        fieldErrors: { name: 'must be unique within the municipality' },
      },
    ])
    render(<NewHubPage />)
    await fill('Parque Central', '40.6405', '-8.6538')
    await save()

    expect(await screen.findAllByText('A hub with this name already exists.')).toHaveLength(2)
    await userEvent.click(screen.getByRole('button', { name: 'Correct values' }))
    expect(document.activeElement).toBe(screen.getByLabelText(/^Name/))
  })

  it('shows other failures without highlighting fields', async () => {
    mockApi(() => [500, { message: 'Server error' }])
    render(<NewHubPage />)
    await fill('Parque Central', '40.6405', '-8.6538')
    await save()

    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
    expect(screen.queryByText('Hub not saved')).toBeNull()
    expect(screen.getByRole('button', { name: 'Save hub' })).toHaveProperty('disabled', false)
  })
})
