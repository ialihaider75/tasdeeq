Feature: Verification lifecycle

  Scenario: A verification is created and later expires
    Given a registered client app with an active API key
    When it creates a verification for claimed number "03001234567" with a 1 second TTL
    Then the verification is "PENDING" with a normalised claimed number "+923001234567"
    When 1 second passes and the expiry sweep runs
    Then the verification is "EXPIRED"

  Scenario: A client app cannot act on another app's verification
    Given two registered client apps, A and B
    When client app A creates a verification
    Then client app B gets a 404 trying to read or cancel it

  Scenario: A client app cancels its own pending verification
    Given a registered client app with an active API key
    When it creates a verification for claimed number "03001234567"
    And it cancels that verification
    Then the verification is "CANCELLED"
