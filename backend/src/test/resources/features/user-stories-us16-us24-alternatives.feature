Feature: US-16 to US-24 alternative and tenant-boundary acceptance behaviors

  @US_16
  Scenario: US-16 Reject telemetry carrying another municipality's identity
    Given a pair of isolated municipalities is provisioned for a telemetry ownership check
    When a battery message uses the owner's serial with the other municipality identifier
    Then the owner vehicle and telemetry history remain untouched

  @US_16
  Scenario: US-16 Expose a processed telemetry value in the live fleet response
    Given a single municipality fleet is provisioned for a deterministic live read
    When the processor accepts a newer battery reading before the live list is fetched
    Then the live list contains the just-processed battery value for that serial

  @US_17
  Scenario: US-17 Keep a faulted vehicle blocked after battery recovery until repair closes
    Given a repair-restricted fleet is ready for fault recovery coverage
    When fault telemetry and then healthy battery telemetry arrive before repair closure
    Then the operator is notified and maintenance keeps availability blocked until closure

  @US_17
  Scenario: US-17 Evaluate the same battery reading against each municipality threshold
    Given two municipalities have distinct booking battery thresholds configured
    When both fleets receive the same battery reading above only the lower threshold
    Then only the fleet under its own higher floor is blocked

  @US_18
  Scenario: US-18 Track severity deadline, assignment and every timestamped transition
    Given a fleet operator and technician are ready for a high severity ticket workflow
    When a high severity ticket is assigned advanced through every state and inspected
    Then the deadline and transition history are persisted for the owning vehicle

  @US_18
  Scenario: US-18 Notify only the owning municipality about a near deadline ticket
    Given two municipalities each have an open ticket approaching its repair deadline
    When the deadline checker is invoked once for both ticket owners
    Then only the matching municipal operator receives the deadline notification

  @US_19
  Scenario: US-19 Reject field reports without a description or for a foreign vehicle
    Given a field worker has a local vehicle and a second municipality vehicle
    When the worker submits an incomplete report and then targets the foreign vehicle
    Then both reports are rejected with no maintenance ticket created

  @US_20
  Scenario: US-20 Show only assigned municipal work in urgency order and a clear empty list
    Given a technician has assigned work alongside unrelated municipal tickets
    When the technician opens the assigned queue and a colleague opens an empty queue
    Then each queue contains only that technician's work in urgency order

  @US_20
  Scenario: US-20 Record an intervention and restore availability when the last repair closes
    Given an assigned repair is the only restriction on a vehicle
    When the technician inspects repairs and closes the ticket
    Then the intervention is in maintenance history and the operator sees an available vehicle

  @US_21
  Scenario: US-21 Block reservations for an automatic fault ticket until closure
    Given a healthy fleet vehicle has no open telemetry fault ticket
    When a critical fault arrives and its ticket is closed after a reservation attempt
    Then the reservation is blocked until closure and the ticket remains tenant scoped

  @US_22
  Scenario: US-22 Hide restricted types and enforce the minimum booking battery
    Given a municipal administrator configures a restricted type and battery floor
    When workers browse and reserve vehicles under those municipal rules
    Then the restricted type is absent from browse and each rejected booking identifies its rule

  @US_22
  Scenario: US-22 Apply hub and payment rules without rewriting earlier transactions
    Given a municipality has a crowded hub and vehicles ready for paid reservations
    When its administrator changes rules and attempts to write another municipality's rules
    Then hub alerts and new deposits use local rules while old snapshots and other tenants remain unchanged

  @US_23
  Scenario: US-23 Filter indicators by period and hub and flag a missed target
    Given municipal trip and readiness history spans multiple hubs and periods
    When the administrator filters indicators to one hub and one reporting period
    Then only matching municipal data is counted and the availability target is marked missed

  @SC_24
  Scenario: SC-24 Mark degraded municipal services and expose scoped alert evidence
    Given one municipality has slow telemetry and an API error while another has separate metrics
    When the health monitor evaluates both municipalities and the administrator opens the alert
    Then local degradation and notification details are visible without exposing the other tenant
