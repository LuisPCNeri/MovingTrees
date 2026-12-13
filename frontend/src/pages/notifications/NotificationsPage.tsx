import { useCallback, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner } from '../../components/form'
import { CELL } from '../../components/Table'
import { TableCard } from '../../components/TableCard'
import { dateTime } from '../../format'
import { describe, listNotifications, markRead, notificationLink, type Notification } from '../../api/notifications'

export function NotificationsPage() {
  const [page, setPage] = useState(0)
  // bumped after a change so the table reloads the read states from the backend
  const [version, setVersion] = useState(0)
  const load = useCallback((signal: AbortSignal) => listNotifications(page, signal), [page])
  const [error, setError] = useState<string | null>(null)

  async function read(n: Notification) {
    setError(null)
    try {
      await markRead(n.id)
      setVersion((v) => v + 1)
    } catch (err) {
      setError(`Could not mark it as read: ${(err as Error).message}`)
    }
  }

  return (
    <AdminLayout active="" breadcrumb="Notifications">
      <h1 className="text-3xl font-bold tracking-tight">Notifications</h1>
      {error && <Banner tone="error">{error}</Banner>}
      <TableCard
        key={version}
        title="All notifications"
        columns={['Notification', 'Received', 'Status']}
        load={load}
        empty="No notifications yet."
        onPage={setPage}
        row={(n) => (
          <tr key={n.id} className={n.read ? '' : 'font-semibold text-slate-900'}>
            <td className={CELL}>
              <Described notification={n} />
            </td>
            <td className={CELL}>{dateTime(n.createdAt)}</td>
            <td className={CELL}>
              {n.read ? (
                <span className="font-normal text-slate-500">Read</span>
              ) : (
                <button type="button" onClick={() => void read(n)} className="font-semibold text-blue-700 hover:underline">
                  Mark as read
                </button>
              )}
            </td>
          </tr>
        )}
      />
    </AdminLayout>
  )
}

function Described({ notification }: { notification: Notification }) {
  const href = notificationLink(notification)
  return href ? (
    <a href={href} className="text-blue-700 hover:underline">
      {describe(notification)}
    </a>
  ) : (
    describe(notification)
  )
}
