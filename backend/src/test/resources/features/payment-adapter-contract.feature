Feature: US-13 replaceable test payment adapter contract

  @US_13
  Scenario: US-13 Replace the test payment adapter without changing deposit behavior
    Given the replaceable payment adapter contract fixture is prepared
    When the ledger adapter and an in-memory processor hold its deposit
    Then both processors record the same test-only deposit without moving money
