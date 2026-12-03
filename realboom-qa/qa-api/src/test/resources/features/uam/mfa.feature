@uam @mfa
Feature: Authenticator app (TOTP) sign-in
  Once an authenticator app is confirmed, signing in needs the password and a current code.

  @regression
  Scenario: Setting up an authenticator app gives a secret
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    And I start setting up an authenticator app
    Then the set-up gives me a secret to scan

  @regression @negative
  Scenario: A wrong code does not confirm the authenticator app
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    And I start setting up an authenticator app
    And I confirm the authenticator app with the code "000000"
    Then the confirmation is refused

  @regression
  Scenario: After confirming the app, sign-in needs the code
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    And I start setting up an authenticator app
    And I confirm the authenticator app with its current code
    Then the authenticator app is confirmed
    When that user signs in
    Then the sign-in asks for the authenticator code
    When that user signs in with the password and the current authenticator code
    Then the sign-in succeeds with a token

  @regression @negative
  Scenario: A wrong authenticator code is refused at sign-in
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    And I start setting up an authenticator app
    And I confirm the authenticator app with its current code
    And that user signs in with the password and the authenticator code "000000"
    Then the sign-in is refused
    And no token is returned
