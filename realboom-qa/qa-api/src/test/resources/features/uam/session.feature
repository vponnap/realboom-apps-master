@uam
Feature: UAM session: refresh and sign-out
  A session can be renewed with a refresh token, each refresh token works once, and signing out ends the session.

  @smoke @negative @readonly @live
  Scenario: A made-up refresh token is refused
    When I refresh the session with a made-up refresh token
    Then the refresh is refused

  @smoke @readonly
  Scenario: Signing out when not signed in does nothing and does not fail
    When I sign out without being signed in
    Then the sign-out succeeds

  @regression
  Scenario: A refresh token gives a new session
    Given I am signed in as the QA admin
    When I refresh the session with my refresh token
    Then the session is refreshed

  @regression @negative
  Scenario: A refresh token cannot be used twice
    Given I am signed in as the QA admin
    When I refresh the session with my refresh token
    And I refresh the session with the refresh token I used before
    Then the refresh is refused

  @regression @negative
  Scenario: After signing out the refresh token no longer works
    Given I am signed in as the QA admin
    When I sign out
    And I refresh the session with the refresh token I used before
    Then the refresh is refused
