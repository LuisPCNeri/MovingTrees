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

// shortcut: path switch with plain <a> links (full reloads), move to a router when navigation grows
export default function App() {
  const path = location.pathname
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
