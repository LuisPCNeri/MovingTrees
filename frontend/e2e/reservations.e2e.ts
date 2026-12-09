import { expect, test } from '@playwright/test'
import { vehicle } from './hubsApi'
import { card, mockReservationsApi, reservation } from './reservationsApi'
import { cover } from './xray'

// SC-10 with the API mocked in memory (see reservationsApi.ts).

test('cancelling a reservation frees the vehicle', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'RESERVED')
  await mockReservationsApi(page, [bike], [reservation(42, bike, 'CONFIRMED')])
  await page.goto('/reservations')

  const reserved = card(page, 'MT-CB-01')
  await reserved.getByRole('button', { name: 'Cancel reservation' }).click()
  await reserved.getByRole('button', { name: 'Yes, cancel it' }).click()
  await expect(reserved).toContainText('This reservation was cancelled.')
  await expect(reserved.getByRole('button', { name: 'Cancel reservation' })).toBeHidden()

  await page.goto('/hubs/1')
  await expect(page.getByRole('table').getByRole('row', { name: /MT-CB-01/ })).toContainText('Available')
})

test('an expired reservation shows as expired and cannot be cancelled', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'AVAILABLE')
  const scooter = vehicle(8, 'MT-CB-02', 'RESERVED')
  await mockReservationsApi(page, [bike, scooter], [reservation(42, bike, 'EXPIRED'), reservation(43, scooter, 'CONFIRMED')])
  await page.goto('/reservations')

  await page.getByLabel('Status').selectOption({ label: 'Expired' })
  await expect(card(page, 'MT-CB-02')).toBeHidden()
  const expired = card(page, 'MT-CB-01')
  await expect(expired).toContainText('Expired')
  await expect(expired).toContainText('Reservation released because it was not collected.')
  await expect(expired.getByRole('button', { name: 'Cancel reservation' })).toBeHidden()
})

test('a started trip cannot be cancelled', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-38')
  const bike = vehicle(7, 'MT-CB-01', 'IN_USE')
  const scooter = vehicle(8, 'MT-CB-02', 'RESERVED')
  const reservations = [reservation(42, bike, 'IN_PROGRESS'), reservation(43, scooter, 'CONFIRMED')]
  await mockReservationsApi(page, [bike, scooter], reservations)
  await page.goto('/reservations')
  await expect(card(page, 'MT-CB-01')).toContainText('In progress')
  await expect(card(page, 'MT-CB-01').getByRole('button', { name: 'Cancel reservation' })).toBeHidden()

  // the worker collects MT-CB-02 while this page is still showing it as confirmed
  reservations[1].status = 'IN_PROGRESS'
  const stale = card(page, 'MT-CB-02')
  await stale.getByRole('button', { name: 'Cancel reservation' }).click()
  await stale.getByRole('button', { name: 'Yes, cancel it' }).click()
  await expect(stale.getByRole('alert')).toHaveText('This reservation can no longer be cancelled: the trip already started or ended.')

  await page.reload()
  await expect(card(page, 'MT-CB-02')).toContainText('In progress')
})
