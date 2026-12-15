import { useEffect, useState } from 'react'
import { currentSession, rolesFor, type Profile } from './api/auth'
import type { ApiError } from './api/users'
import { SessionContext } from './components/session'
import { navigate, takesOverClick } from './nav'
import { ForbiddenPage } from './pages/ForbiddenPage'
import { LoginPage } from './pages/LoginPage'
import { DashboardPage } from './pages/admin/DashboardPage'
import { HealthAlertPage } from './pages/admin/HealthAlertPage'
import { SystemHealthPage } from './pages/admin/SystemHealthPage'
import { NewUserPage } from './pages/admin/NewUserPage'
import { UserDetailPage } from './pages/admin/UserDetailPage'
import { RulesHistoryPage } from './pages/admin/RulesHistoryPage'
import { RulesPage } from './pages/admin/RulesPage'
import { UsersPage } from './pages/admin/UsersPage'
import { FleetDashboardPage } from './pages/fleet/FleetDashboardPage'
import { LiveFleetPage } from './pages/fleet/LiveFleetPage'
import { NewVehiclePage } from './pages/fleet/NewVehiclePage'
import { VehiclePage } from './pages/fleet/VehiclePage'
import { VehiclesPage } from './pages/fleet/VehiclesPage'
import { VehicleTypesPage } from './pages/fleet/VehicleTypesPage'
import { AlertsPage } from './pages/alerts/AlertsPage'
import { HubsOverviewPage } from './pages/hubs/HubsOverviewPage'
import { HubPage } from './pages/hubs/HubPage'
import { HubsPage } from './pages/hubs/HubsPage'
import { NewHubPage } from './pages/hubs/NewHubPage'
import { ReservationsPage } from './pages/reservations/ReservationsPage'
import { ReservationPage } from './pages/reservations/ReservationPage'
import { ReserveVehiclePage } from './pages/reservations/ReserveVehiclePage'
import { ReportProblemPage } from './pages/reports/ReportProblemPage'
import { InterventionPage } from './pages/tech/InterventionPage'
import { TechTicketPage } from './pages/tech/TechTicketPage'
import { TechTicketsPage } from './pages/tech/TechTicketsPage'
import { TicketPage } from './pages/maintenance/TicketPage'
import { NewTicketPage } from './pages/maintenance/NewTicketPage'
import { MaintenancePage } from './pages/maintenance/MaintenancePage'
import { NotificationsPage } from './pages/notifications/NotificationsPage'
import { PaymentConfigPage } from './pages/payments/PaymentConfigPage'
import { PaymentPage } from './pages/payments/PaymentPage'
import { PaymentsPage } from './pages/payments/PaymentsPage'
import { TripPage } from './pages/trips/TripPage'
import { TripsPage } from './pages/trips/TripsPage'
import { ActiveTripPage } from './pages/trips/ActiveTripPage'
import { BrowseVehiclesPage } from './pages/vehicles/BrowseVehiclesPage'
import { WorkerVehiclePage } from './pages/vehicles/WorkerVehiclePage'
import { RecommendPage } from './pages/recommendations/RecommendPage'

/** The screen for a path; a plain switch, since the app has no router library. */
function screen(path: string) {
  if (path === '/forbidden') return <ForbiddenPage />
  if (path === '/admin/users') return <UsersPage />
  if (path === '/admin/dashboard') return <DashboardPage />
  if (path === '/admin/system-health') return <SystemHealthPage />
  const healthAlert = path.match(/^\/admin\/system-health\/alerts\/(\d+)$/)
  if (healthAlert) return <HealthAlertPage id={healthAlert[1]} />
  if (path === '/admin/rules') return <RulesPage />
  if (path === '/admin/rules/history') return <RulesHistoryPage />
  if (path === '/admin/users/new') return <NewUserPage />
  const detail = path.match(/^\/admin\/users\/([^/]+)$/)
  if (detail) return <UserDetailPage id={detail[1]} />
  if (path === '/maintenance') return <MaintenancePage />
  if (path === '/maintenance/new') return <NewTicketPage />
  // digits only, so /maintenance/new stays free for the form
  const ticket = path.match(/^\/maintenance\/(\d+)$/)
  if (ticket) return <TicketPage id={ticket[1]} />
  if (path === '/notifications') return <NotificationsPage />
  if (path === '/admin/payments') return <PaymentsPage />
  if (path === '/admin/payments/config') return <PaymentConfigPage />
  const payment = path.match(/^\/admin\/payments\/(\d+)$/)
  if (payment) return <PaymentPage id={payment[1]} />
  if (path === '/alerts') return <AlertsPage />
  if (path === '/hubs') return <HubsPage />
  if (path === '/hubs/new') return <NewHubPage />
  if (path === '/hubs/overview') return <HubsOverviewPage />
  // digits only, so /hubs/new stays free for the registration page
  const hub = path.match(/^\/hubs\/(\d+)$/)
  if (hub) return <HubPage id={hub[1]} />
  if (path === '/fleet/dashboard') return <FleetDashboardPage />
  if (path === '/fleet/vehicles') return <VehiclesPage />
  if (path === '/fleet/vehicles/new') return <NewVehiclePage />
  if (path === '/fleet/live') return <LiveFleetPage />
  if (path === '/fleet/vehicle-types') return <VehicleTypesPage />
  const vehicle = path.match(/^\/fleet\/vehicles\/([^/]+)$/)
  if (vehicle) return <VehiclePage id={vehicle[1]} />
  if (path === '/reservations') return <ReservationsPage />
  const reservation = path.match(/^\/reservations\/([^/]+)$/)
  if (reservation) return <ReservationPage id={reservation[1]} />
  if (path === '/recommend') return <RecommendPage />
  if (path === '/report-problem') return <ReportProblemPage />
  if (path === '/trips') return <TripsPage />
  if (path === '/trips/active') return <ActiveTripPage />
  // digits only, so /trips/active stays free
  const trip = path.match(/^\/trips\/(\d+)$/)
  if (trip) return <TripPage id={trip[1]} />
  if (path === '/vehicles') return <BrowseVehiclesPage />
  // the hub comes in the link because field workers can only read vehicles through their hub's list
  const workerVehicle = path.match(/^\/vehicles\/(\d+)$/)
  if (workerVehicle) return <WorkerVehiclePage id={workerVehicle[1]} hubId={new URLSearchParams(location.search).get('hub')} />
  const reserve = path.match(/^\/vehicles\/([^/]+)\/reserve$/)
  if (reserve) return <ReserveVehiclePage id={reserve[1]} />
  if (path === '/tech/tickets') return <TechTicketsPage />
  const techTicket = path.match(/^\/tech\/tickets\/(\d+)$/)
  if (techTicket) return <TechTicketPage id={techTicket[1]} />
  const work = path.match(/^\/tech\/tickets\/(\d+)\/intervention$/)
  if (work) return <InterventionPage id={work[1]} />
  return <LoginPage />
}

type SessionState = { status: 'loading' } | { status: 'signedIn'; profile: Profile } | { status: 'signedOut' } | { status: 'unknown' }

/** Swaps screens on in-app link clicks without reloading, and checks the page's role against the session first. */
export default function App() {
  const [url, setUrl] = useState(location.pathname + location.search)
  const [session, setSession] = useState<SessionState>({ status: 'loading' })
  const path = location.pathname

  useEffect(() => {
    const controller = new AbortController()
    currentSession(controller.signal)
      .then((profile) => setSession({ status: 'signedIn', profile }))
      .catch((error: ApiError) => {
        if (error.name === 'AbortError') return
        // only a 401 proves there is no session; other failures leave the page to the backend's own checks
        setSession({ status: error.status === 401 ? 'signedOut' : 'unknown' })
      })
    return () => controller.abort()
  }, [])

  useEffect(() => {
    const sync = () => {
      setUrl(location.pathname + location.search)
      window.scrollTo(0, 0)
    }
    const onClick = (e: MouseEvent) => {
      if (!takesOverClick(e)) return
      e.preventDefault()
      navigate((e.target as Element).closest('a')!.getAttribute('href')!)
    }
    window.addEventListener('popstate', sync)
    document.addEventListener('click', onClick)
    return () => {
      window.removeEventListener('popstate', sync)
      document.removeEventListener('click', onClick)
    }
  }, [])

  const roles = rolesFor(path)
  const redirect = !roles
    ? null
    : session.status === 'signedOut'
      ? '/'
      : session.status === 'signedIn' && !roles.includes(session.profile.role)
        ? '/forbidden'
        : null

  useEffect(() => {
    if (redirect) navigate(redirect)
  }, [redirect])

  // a guarded page waits for the session, so it never renders (or asks for data) for the wrong role
  const waiting = roles && (session.status === 'loading' || redirect)
  return (
    <SessionContext.Provider value={session.status === 'signedIn' ? session.profile : null}>
      {waiting ? (
        <CheckingSession />
      ) : (
        <div key={url} className="page-enter">
          {screen(path)}
        </div>
      )}
    </SessionContext.Provider>
  )
}

function CheckingSession() {
  return (
    <main aria-busy="true" className="grid min-h-screen place-items-center px-6">
      <p role="status" className="flex items-center gap-3 text-sm font-medium text-slate-600">
        <span aria-hidden className="size-2 animate-pulse rounded-full bg-brand" />
        Checking your session…
      </p>
    </main>
  )
}
