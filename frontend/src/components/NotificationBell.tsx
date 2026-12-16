import { useEffect, useState } from 'react'
import { Bell } from 'lucide-react'
import { countUnread, NOTIFICATIONS_READ } from '../api/notifications'

/** Header link to /notifications with the number of unread notifications. */
export function NotificationBell() {
  const [unread, setUnread] = useState(0)

  useEffect(() => {
    const ctrl = new AbortController()
    // a failed count just leaves the bell without a badge
    const refresh = () =>
      countUnread(ctrl.signal)
        .then((page) => setUnread(page.totalElements))
        .catch(() => {})
    void refresh()
    addEventListener(NOTIFICATIONS_READ, refresh)
    return () => {
      ctrl.abort()
      removeEventListener(NOTIFICATIONS_READ, refresh)
    }
  }, [])

  return (
    <a
      href="/notifications"
      aria-label={unread ? `Notifications, ${unread} unread` : 'Notifications'}
      className="relative ml-auto rounded-lg p-2 text-slate-600 hover:bg-slate-100 hover:text-slate-900"
    >
      <Bell className="size-5" aria-hidden />
      {unread > 0 && (
        <span
          aria-hidden
          className="absolute -top-0.5 -right-0.5 flex h-4.5 min-w-4.5 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-semibold text-white"
        >
          {unread > 99 ? '99+' : unread}
        </span>
      )}
    </a>
  )
}
