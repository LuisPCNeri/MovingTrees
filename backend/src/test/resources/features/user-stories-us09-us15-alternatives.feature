Feature: Alternative acceptance flows for reservations, trips, payments and fleet registry

  @US_09
  Scenario: US-09 Schedule a reservation and activate its vehicle at the reserved window
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo schedules a future reservation and its window opens
    Then the reservation snapshot and scheduled vehicle transition are recorded

  @US_09
  Scenario: US-09 Reject one of two concurrent requests for the same vehicle
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When two field workers request the same immediate vehicle use together
    Then only one request is confirmed and the other receives a conflict

  @US_09
  Scenario: US-09 Reject a reservation below the municipal battery minimum
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo requests a vehicle below the configured battery threshold
    Then the battery rule explains the rejection and no reservation is stored

  @US_10
  Scenario: US-10 Cancel an unstarted reservation and release its deposit
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo cancels an unstarted reservation with a held deposit
    Then the vehicle and deposit are released and cancellation history remains

  @US_10
  Scenario: US-10 Expire an uncollected reservation at its pickup deadline
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When the lifecycle check passes a reservation pickup deadline
    Then the reservation expires with history and the vehicle is released

  @US_10
  Scenario: US-10 Refuse cancellation after a trip has started
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo tries to cancel a reservation with an active trip
    Then cancellation is rejected and the trip remains active

  @US_11
  Scenario: US-11 Start a trip with its vehicle and origin metadata recorded
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo starts a valid immediate reservation
    Then the active trip metadata and in-use vehicle state are persisted

  @US_11
  Scenario: US-11 Keep a trip open after a foreign hub is rejected
    Given a foreign tenant is ready for hub authorization checks
    When Paulo retries the trip end at his authorized hub
    Then the foreign hub is rejected and another worker sees the returned vehicle

  @US_12
  Scenario: US-12 List only the worker's active and past trips with filters
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo opens his filtered active and past trip history
    Then only his matching trips and their active or past states are returned

  @US_12
  Scenario: US-12 Show deposit overtime and total charge details
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo opens the charges for a completed trip
    Then the separate charge amounts and their total are returned

  @US_13
  Scenario: US-13 Keep payment configuration isolated between municipalities
    Given two fresh municipalities are ready for payment configuration isolation
    When Francisca changes payment values for her municipality
    Then her configuration changes without altering the other municipality

  @US_13
  Scenario: US-13 Record a test deposit against the worker team's account
    Given a fresh municipality fixture is ready for lifecycle alternatives
    When Paulo starts a use with a configured deposit
    Then the test ledger identifies the worker team and vehicle account association

  @US_14
  Scenario: US-14 Filter payment history by team and period across tenant boundaries
    Given two fresh municipalities are ready for payment history isolation
    When Francisca filters payment movements for one team and period
    Then only matching local movements and authorized test details are visible

  @US_15
  Scenario: US-15 Associate each simulator registry vehicle with its municipality
    Given two fresh municipalities are ready for simulator registry association checks
    When the authenticated simulator registry is read
    Then each fixture vehicle is associated with its own municipality and hub
