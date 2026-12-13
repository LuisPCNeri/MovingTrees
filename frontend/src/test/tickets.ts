/** A ticket as GET /technician/tickets returns it: #7, a HIGH brake fault on MT-CB-01 at Parque Central. */
export const assignedTicket = (status: string, deadline: string) => ({
  id: 7,
  type: 'brake_failure',
  severity: 'HIGH',
  deadline,
  status,
  vehicleId: 3,
  vehicleSerial: 'MT-CB-01',
  hubId: 1,
  hubName: 'Parque Central',
})
