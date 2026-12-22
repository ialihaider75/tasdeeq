Feature: Verification cancellation

  Scenario: A client app cancels its own pending verification
    Given a registered client app with an active API key
    When it creates a verification for claimed number "03001234567"
    And it cancels that verification
    Then the verification is "CANCELLED"
