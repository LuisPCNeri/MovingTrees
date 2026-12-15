Feature: Replaceable telemetry ingestion

  @US_16 @ADAPTER_REPLACEMENT
  Scenario: An alternate telemetry source uses the existing vehicle processing path
    Given a registered vehicle is ready for an alternate telemetry source
    When the alternate source emits a battery reading for that vehicle
    Then the vehicle state and telemetry history reflect the event
