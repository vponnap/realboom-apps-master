@uam @users
Feature: UAM user management
  Staff with the right access can create, find, change, suspend and delete user accounts, and bad input is refused.

  @regression
  Scenario: A new user can be created and read back
    Given I am signed in as the QA admin
    When I create a user with a unique username
    Then the user is created
    When I read that user
    Then the user details show the username

  @regression
  Scenario: A new active user can sign in
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    Then the sign-in succeeds with a token

  @regression
  Scenario: A user can be found by searching for the username
    Given I am signed in as the QA admin
    And an active user exists
    When I search the users for that username
    Then the search finds that user

  @regression
  Scenario: The full name of a user can be changed
    Given I am signed in as the QA admin
    And an active user exists
    When I change the full name of that user to "QA Renamed User"
    And I read that user
    Then the user details show the full name "QA Renamed User"

  @regression
  Scenario: A suspended user cannot sign in
    Given I am signed in as the QA admin
    And an active user exists
    When I set the status of that user to SUSPENDED
    Then the user status is SUSPENDED
    When that user signs in
    Then the sign-in is refused
    And no token is returned

  @regression
  Scenario: A deleted user is gone
    Given I am signed in as the QA admin
    And an active user exists
    When I delete that user
    Then the delete succeeds
    When I read that user
    Then the item can no longer be found

  @regression @negative
  Scenario: A second user with the same username is refused
    Given I am signed in as the QA admin
    And an active user exists
    When I create a user with the same username again
    Then the request is refused because the username is already in use

  @regression @negative
  Scenario: A user without a username is refused
    Given I am signed in as the QA admin
    When I create a user without a username
    Then the request is refused as invalid

  @regression @negative
  Scenario: A user with an invalid email address is refused
    Given I am signed in as the QA admin
    When I create a user with the email "not-an-email"
    Then the request is refused as invalid

  @smoke @negative @readonly @live
  Scenario: Nobody can create a user without signing in
    When I create a user without signing in
    Then the request is not allowed
