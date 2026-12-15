Feature: Additional acceptance flows for user stories US-01 through US-08

  @US_01
  Scenario: Changing a worker role preserves trip and maintenance history
    Given a fresh alternative-flow fixture for "US-01" is initialized
    When the municipal administrator changes the worker role after trip and report history exists
    Then the role change leaves both historical records available

  @US_01
  Scenario: A municipal administrator cannot discover or modify a foreign account
    Given a fresh alternative-flow fixture for "US-01" is initialized
    When the municipal administrator looks up and updates a foreign account
    Then both foreign-account requests conceal the account and leave it unchanged

  @US_02
  Scenario: Wrong and inactive credentials receive the same generic denial
    Given a fresh alternative-flow fixture for "US-02" is initialized
    When a worker submits wrong credentials and an inactive account submits its password
    Then both sign-in failures are indistinguishable generic denials

  @US_02
  Scenario: A worker can browse only local fleet data
    Given a fresh alternative-flow fixture for "US-02" is initialized
    When the worker browses local vehicles and requests a foreign hub
    Then only local fleet data is returned and the foreign hub is hidden

  @US_03
  Scenario: Editing and removing a vehicle retains its trip and maintenance history
    Given a fresh alternative-flow fixture for "US-03" is initialized
    When the operator edits and removes a vehicle with recorded history
    Then the vehicle is removed from inventory but its history remains accessible

  @US_03
  Scenario: Duplicate serials and negative vehicle-type characteristics are rejected
    Given a fresh alternative-flow fixture for "US-03" is initialized
    When the operator submits a duplicate serial and a negative type capacity
    Then each invalid field is identified and neither invalid record is stored

  @US_04
  Scenario: A reservation and trip move a vehicle through its lifecycle
    Given a fresh alternative-flow fixture for "US-04" is initialized
    When the worker reserves the vehicle then starts and ends a trip
    Then the recorded lifecycle includes reserved in-use and available states

  @US_04
  Scenario: Retired and maintenance vehicles cannot return directly to available
    Given a fresh alternative-flow fixture for "US-04" is initialized
    When the operator attempts to revive retired and maintenance vehicles
    Then both invalid transitions are rejected and neither vehicle is bookable

  @US_05
  Scenario: In-use and cross-tenant vehicle transfers are rejected
    Given a fresh alternative-flow fixture for "US-05" is initialized
    When the operator transfers an in-use vehicle to missing and foreign hubs
    Then every rejected transfer leaves the vehicle at its original hub

  @US_06
  Scenario: Occupancy above the configured maximum raises a visible alert
    Given a fresh alternative-flow fixture for "US-06" is initialized
    When the operator assigns one vehicle above the hub maximum
    Then an active maximum-capacity alert is stored and shown to the operator

  @US_07
  Scenario: Browsing excludes low-battery maintained and team-restricted vehicles
    Given a fresh alternative-flow fixture for "US-07" is initialized
    When the worker filters the hub fleet for load and autonomy
    Then only a suitable unrestricted vehicle with its specifications is returned

  @US_08
  Scenario: Recommendations identify unmet load and distance requirements
    Given a fresh alternative-flow fixture for "US-08" is initialized
    When the worker requests vehicles beyond available load and autonomy
    Then each recommendation response names the unmet requirement

  @US_08
  Scenario: Recommendations rank suitable vehicles and exclude blocked or restricted types
    Given a fresh alternative-flow fixture for "US-08" is initialized
    When the worker requests the best vehicle for a route with local restrictions
    Then the most suitable eligible vehicle ranks first with its specifications
