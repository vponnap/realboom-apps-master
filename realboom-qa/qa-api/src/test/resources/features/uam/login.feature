@uam
Feature: UAM sign-in
  Everyone signs in through UAM. A wrong or incomplete sign-in must be refused and must never return a token.

  @smoke @negative @readonly @live
  Scenario: A wrong password is refused
    When I sign in as "no.such.user@example.com" with password "Wrong-password-1"
    Then the sign-in is refused
    And no token is returned

  @smoke @negative @readonly @live
  Scenario: An empty sign-in request is refused
    When I sign in with an empty request
    Then the sign-in is refused
    And no token is returned

  @smoke @readonly @live
  Scenario: A valid staff account signs in
    Given the QA admin credentials are configured
    When I sign in with the QA admin credentials
    Then the sign-in succeeds with a token
