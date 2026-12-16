import { expect, test } from '@playwright/test'
import { HOME, PNG_1X1, signedInPage, uniqueToken, USERS } from '../support'

test('a reported problem becomes a ticket repaired by a technician and the vehicle is reservable again', async ({ browser }) => {
  const token = uniqueToken()
  const description = `Brake lever is loose ${token}`
  const notes = `Replaced brake lever ${token}`

  const worker = await signedInPage(browser, USERS.worker, HOME.worker)
  await worker.page.goto('/report-problem')
  await expect(worker.page.getByRole('heading', { name: 'Report a problem' })).toBeVisible()
  await worker.page.getByLabel('Hub').selectOption({ label: 'E2E Central Hub' })
  await worker.page
    .getByRole('combobox', { name: 'Vehicle', exact: true })
    .selectOption({ label: 'E2E-BIKE-03 · E2E Cargo Bike' })
  await worker.page.getByLabel(/^Description/).fill(description)
  await worker.page.getByLabel(/^Photo/).setInputFiles({ name: 'problem.png', mimeType: 'image/png', buffer: PNG_1X1 })
  await expect(worker.page.getByRole('img', { name: 'Photo preview' })).toBeVisible()
  await worker.page.getByRole('button', { name: 'Send report' }).click()

  const status = worker.page.getByRole('status')
  await expect(status).toContainText(/Report sent\. Ticket #\d+ was opened for E2E-BIKE-03\./)
  const statusText = await status.textContent()
  const ticketId = Number(statusText?.match(/Ticket #(\d+)/)?.[1])
  expect(ticketId).toBeGreaterThan(0)

  const operator = await signedInPage(browser, USERS.operator, HOME.operator)
  const queue = operator.page
  await queue.goto('/maintenance')
  await expect(queue.getByRole('heading', { name: 'Maintenance' })).toBeVisible()
  const queueRow = queue.getByRole('row', { name: new RegExp(`^#${ticketId} `) })
  await expect(queueRow).toContainText('E2E-BIKE-03')
  await expect(queueRow).toContainText('Other')
  await expect(queueRow).toContainText('Field report')
  await expect(queueRow).toContainText('Medium')
  await expect(queueRow).toContainText('Open')

  await queue.getByRole('link', { name: `#${ticketId}` }).click()
  await expect(queue).toHaveURL(new RegExp(`/maintenance/${ticketId}$`))
  await expect(queue.getByRole('heading', { level: 1, name: `Ticket #${ticketId}` })).toBeVisible()
  await expect(queue.getByRole('article')).toContainText('Medium · Open')
  const report = queue.getByRole('region', { name: 'Field report' })
  await expect(report).toContainText(description)
  const photo = report.getByRole('img', { name: 'Photo reported for E2E-BIKE-03' })
  await expect(photo).toBeVisible()
  await expect.poll(() => photo.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(1)

  await queue.getByLabel('Technician').selectOption({ label: 'E2E Technician' })
  await queue.getByRole('button', { name: 'Assign' }).click()
  await expect(queue.getByRole('article')).toContainText('Assigned toE2E Technician')
  await expect(queue.getByRole('region', { name: 'History' })).toContainText('Assigned to E2E Technician')

  const tech = await signedInPage(browser, USERS.tech, HOME.tech)
  const tickets = tech.page
  const card = tickets
    .getByRole('list', { name: 'Assigned tickets' })
    .getByRole('listitem')
    .filter({ hasText: `#${ticketId}` })
  await expect(card).toContainText('Other on E2E-BIKE-03')
  await card.getByRole('link', { name: 'Other on E2E-BIKE-03' }).click()
  await expect(tickets).toHaveURL(new RegExp(`/tech/tickets/${ticketId}$`))
  await tickets.getByRole('link', { name: 'Record work or close' }).click()
  await expect(tickets).toHaveURL(new RegExp(`/tech/tickets/${ticketId}/intervention$`))

  await tickets.getByRole('button', { name: 'Record intervention' }).click()
  await expect(tickets.getByText('Choose what you did.')).toBeVisible()
  await tickets.getByRole('radio', { name: 'Repair' }).check()
  await tickets.getByRole('button', { name: 'Record intervention' }).click()
  await expect(tickets.getByText('Describe the repair.')).toBeVisible()
  await tickets.getByLabel(/^Notes/).fill(notes)
  await tickets.getByRole('button', { name: 'Record intervention' }).click()
  await expect(tickets.getByText('Repair recorded.')).toBeVisible()

  await tickets.getByRole('button', { name: 'Close ticket' }).click()
  await tickets.getByRole('alertdialog').getByRole('button', { name: 'Yes, close ticket' }).click()
  await expect(tickets.getByRole('status')).toContainText(`Ticket #${ticketId} closed.`)
  await tickets.goto(`/tech/tickets/${ticketId}`)
  await expect(tickets.getByRole('alert')).toHaveText('This ticket is closed or no longer assigned to you.')
  await tech.context.close()

  await queue.reload()
  await expect(queue.getByText('This ticket is closed.')).toBeVisible()
  await expect(queue.getByRole('region', { name: 'Interventions' })).toContainText(`Repair: ${notes}`)
  await expect(queue.getByRole('region', { name: 'History' })).toContainText('Resolved → Closed')
  await operator.context.close()

  await worker.page.reload()
  await worker.page.goto('/vehicles')
  await worker.page.getByLabel('Hub').selectOption({ label: 'E2E Central Hub' })
  await expect(worker.page.getByRole('link', { name: 'Reserve E2E-BIKE-03' })).toBeVisible()
  await worker.context.close()
})
