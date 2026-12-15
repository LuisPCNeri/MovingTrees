Feature: User story acceptance behaviors

  # Each story has a tagged scenario so the suite is traceable to docs/checkpoints/I2/user-stories.md.
  # US-15's simulator-side generation and independence remain covered by the simulator pytest suite.

  @US_01
  Scenario: US-01 Register, activate and manage municipal users
    Given the acceptance fixture for "US-01" is prepared
    When Francisca registers and activates a user in her municipality
    Then the resulting state is visible and consistent

  @US_02
  Scenario: US-02 Sign in with role and municipality restrictions
    Given the acceptance fixture for "US-02" is prepared
    When Paulo signs in and attempts a fleet-operator-only action
    Then the resulting state is visible and consistent

  @US_03
  Scenario: US-03 Register vehicle types and vehicles
    Given the acceptance fixture for "US-03" is prepared
    When André creates a cargo-bike type and registers a vehicle
    Then the resulting state is visible and consistent

  @US_04
  Scenario: US-04 Apply vehicle lifecycle transitions and activation
    Given the acceptance fixture for "US-04" is prepared
    When André deactivates and reactivates an available vehicle
    Then the resulting state is visible and consistent

  @US_05
  Scenario: US-05 Register hubs and transfer vehicles
    Given the acceptance fixture for "US-05" is prepared
    When André registers a hub and transfers a vehicle there
    Then the resulting state is visible and consistent

  @US_06
  Scenario: US-06 Detect hub occupancy breaches and recovery
    Given the acceptance fixture for "US-06" is prepared
    When André resolves a hub occupancy breach by transferring a vehicle
    Then the resulting state is visible and consistent

  @US_07
  Scenario: US-07 Browse and filter bookable vehicles
    Given the acceptance fixture for "US-07" is prepared
    When Paulo filters bookable vehicles by type, load and autonomy
    Then the resulting state is visible and consistent

  @US_08
  Scenario: US-08 Recommend a vehicle suitable for task load and distance
    Given the acceptance fixture for "US-08" is prepared
    When Paulo requests a recommendation for his task load and distance
    Then the resulting state is visible and consistent

  @US_09
  Scenario: US-09 Reserve a vehicle without conflicts
    Given the acceptance fixture for "US-09" is prepared
    When Paulo immediately reserves an available vehicle
    Then the resulting state is visible and consistent

  @US_10
  Scenario: US-10 Cancel or expire an uncollected reservation
    Given the acceptance fixture for "US-10" is prepared
    When Paulo cancels an unstarted reservation
    Then the resulting state is visible and consistent

  @US_11
  Scenario: US-11 Start and end a trip at an authorized hub
    Given the acceptance fixture for "US-11" is prepared
    When Paulo ends a trip at an authorized destination hub
    Then the resulting state is visible and consistent

  @US_12
  Scenario: US-12 Review personal active and past trips and charges
    Given the acceptance fixture for "US-12" is prepared
    When Paulo opens his trip history
    Then the resulting state is visible and consistent

  @US_13
  Scenario: US-13 Process deposits and overtime through the test ledger
    Given the acceptance fixture for "US-13" is prepared
    When Francisca configures charges and Paulo starts a vehicle use
    Then the resulting state is visible and consistent

  @US_14
  Scenario: US-14 Consult payment history by team
    Given the acceptance fixture for "US-14" is prepared
    When Francisca consults payment history for her team
    Then the resulting state is visible and consistent

  @US_15
  Scenario: US-15 Associate registered fleet data with municipalities for the simulator
    Given the acceptance fixture for "US-15" is prepared
    When the simulator requests the authenticated fleet registry
    Then the resulting state is visible and consistent

  @US_16
  Scenario: US-16 Consume telemetry and update live vehicle state
    Given the acceptance fixture for "US-16" is prepared
    When battery telemetry arrives for a registered vehicle
    Then the resulting state is visible and consistent

  @US_17
  Scenario: US-17 Block vehicles with low battery or faults
    Given the acceptance fixture for "US-17" is prepared
    When low battery blocks booking and a later charge restores availability
    Then the resulting state is visible and consistent

  @US_18
  Scenario: US-18 Create and track maintenance tickets
    Given the acceptance fixture for "US-18" is prepared
    When André creates a maintenance ticket and assigns a technician
    Then the resulting state is visible and consistent

  @US_19
  Scenario: US-19 Report a vehicle problem from the field
    Given the acceptance fixture for "US-19" is prepared
    When Paulo reports a vehicle problem with a photo
    Then the resulting state is visible and consistent

  @US_20
  Scenario: US-20 Record technician work and close repairs
    Given the acceptance fixture for "US-20" is prepared
    When Pedro records a repair intervention on an assigned ticket
    Then the resulting state is visible and consistent

  @US_21
  Scenario: US-21 Create a deduplicated maintenance ticket from telemetry
    Given the acceptance fixture for "US-21" is prepared
    When a critical telemetry fault arrives for a vehicle
    Then the resulting state is visible and consistent

  @US_22
  Scenario: US-22 Apply municipal rules only to new local operations
    Given the acceptance fixture for "US-22" is prepared
    When Francisca configures the rules for her municipality
    Then the resulting state is visible and consistent

  @US_23
  Scenario: US-23 Calculate municipal service indicators
    Given the acceptance fixture for "US-23" is prepared
    When Francisca reviews her municipal service indicators
    Then the resulting state is visible and consistent

  @SC_24
  Scenario: SC-24 Report municipal service health without exposing other tenants
    Given the acceptance fixture for "SC-24" is prepared
    When Francisca reviews local technical service performance
    Then the resulting state is visible and consistent

  @CROSS_WORKFLOW
  Scenario: Reservation, trip, ledger, vehicle availability and hub inventory stay consistent
    # This invariant crosses controller/service boundaries and is easy to break even when each
    # endpoint passes its isolated tests.
    Given the acceptance fixture for "CROSS_WORKFLOW" is prepared
    When Paulo reserves, rides, and returns a vehicle across the platform
    Then the resulting state is visible and consistent

  @SESSION_SECURITY
  Scenario: Logout invalidates the session and a role change updates permissions on next login
    # Permission changes and session invalidation are security boundaries, not only UI behavior.
    Given the acceptance fixture for "SESSION_SECURITY" is prepared
    When a signed-out user signs in again after a role change
    Then the resulting state is visible and consistent
