// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { Vehicle } from '../../api/vehicles'
import { RecommendPage } from './RecommendPage'

const bike = (id: number, code: string, batteryPercent: number): Vehicle => ({
  id,
  code,
  name: 'Electric cargo bike',
  type: 'Cargo bike',
  hubName: 'Parque Central · North Hub',
  batteryPercent,
  rangeKm: 42,
  payloadKg: 80,
})

afterEach(cleanup)

const input = (label: RegExp) => screen.getByLabelText(label) as HTMLInputElement
async function search(load = '40', distance = '18') {
  await userEvent.type(input(/^Estimated load/), load)
  await userEvent.type(input(/^Total distance/), distance)
  await find()
}
const ranked = { vehicles: [bike(24, 'MT-024', 86), bike(27, 'MT-027', 68)], unmet: [] }
const find = () => userEvent.click(screen.getByRole('button', { name: 'Find the best vehicle' }))

describe('RecommendPage', () => {
  it('opens in the field worker area with Recommendations selected', () => {
    render(<RecommendPage />)
    expect(screen.getByText('Recommendations', { selector: '[aria-current="page"]' })).toBeTruthy()
  })

  it('asks for the load and the distance before searching', { meta: { requirements: ['MT-36'] } }, async () => {
    render(<RecommendPage />)
    await find()

    expect(screen.getByText('Enter the load in kg, more than 0.')).toBeTruthy()
    expect(screen.getByText('Enter the total distance in km, more than 0.')).toBeTruthy()
    expect(input(/^Estimated load/).getAttribute('aria-invalid')).toBe('true')
    expect(screen.queryByRole('status')).toBeNull()
  })

  it('rejects a load or distance of zero', { meta: { requirements: ['MT-36'] } }, async () => {
    render(<RecommendPage />)
    await search('0', '18')

    expect(screen.getByText('Enter the load in kg, more than 0.')).toBeTruthy()
    expect(screen.queryByText(/total distance in km/)).toBeNull()
  })

  it('accepts valid requirements', { meta: { requirements: ['MT-36'] } }, async () => {
    render(<RecommendPage />)
    await search()

    expect(input(/^Estimated load/).getAttribute('aria-invalid')).toBe('false')
    expect(screen.getByRole('status').textContent).toBe('Recommendations are not available yet.')
  })

  it('sends the requirements and lists the vehicles in ranked order', { meta: { requirements: ['MT-36'] } }, async () => {
    const onSearch = vi.fn().mockResolvedValue(ranked)
    render(<RecommendPage onSearch={onSearch} />)
    await search('40', '18')

    expect(onSearch).toHaveBeenCalledWith({ loadKg: 40, distanceKm: 18 })
    expect(await screen.findByRole('heading', { name: '2 options for your task' })).toBeTruthy()
    const [first, second] = screen.getAllByRole('listitem')
    expect(first.textContent).toContain('Cargo bike · MT-024')
    expect(first.textContent).toContain('1st choice')
    expect(second.textContent).toContain('Cargo bike · MT-027')
    expect(second.textContent).toContain('2nd choice')
  })

  it('links every suggestion to its reservation page', { meta: { requirements: ['MT-36'] } }, async () => {
    render(<RecommendPage onSearch={() => Promise.resolve(ranked)} />)
    await search()

    const [first, second] = await screen.findAllByRole('listitem')
    expect(within(first).getByRole('link', { name: 'Reserve recommendation' }).getAttribute('href')).toBe('/vehicles/24/reserve')
    expect(within(second).getByRole('link', { name: 'Reserve MT-027' }).getAttribute('href')).toBe('/vehicles/27/reserve')
  })

  it('shows why the search failed', async () => {
    render(<RecommendPage onSearch={() => Promise.reject(new Error('Could not reach the server. Try again.'))} />)
    await search()

    expect((await screen.findByRole('alert')).textContent).toBe('Could not reach the server. Try again.')
    expect(screen.queryByRole('listitem')).toBeNull()
  })

  it('names the requirement no vehicle meets', { meta: { requirements: ['MT-36'] } }, async () => {
    render(<RecommendPage onSearch={() => Promise.resolve({ vehicles: [], unmet: ['loadKg'] })} />)
    await search('120', '18')

    expect(await screen.findByRole('heading', { name: 'No suitable vehicle available' })).toBeTruthy()
    expect(screen.getByText('No vehicle available can carry 120 kg.')).toBeTruthy()
    expect(screen.queryByRole('listitem')).toBeNull()
  })

  it('names every requirement no vehicle meets', { meta: { requirements: ['MT-36'] } }, async () => {
    render(<RecommendPage onSearch={() => Promise.resolve({ vehicles: [], unmet: ['loadKg', 'distanceKm'] })} />)
    await search('120', '60')

    expect(await screen.findByText('No vehicle available can carry 120 kg or cover 60 km.')).toBeTruthy()
  })

  it('takes the worker back to the requirement to adjust', async () => {
    render(<RecommendPage onSearch={() => Promise.resolve({ vehicles: [], unmet: ['distanceKm'] })} />)
    await search('40', '60')
    await userEvent.click(await screen.findByRole('button', { name: 'Adjust load and distance' }))

    expect(document.activeElement).toBe(input(/^Total distance/))
  })
})
