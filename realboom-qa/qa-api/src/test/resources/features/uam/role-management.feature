@uam @roles
Feature: UAM role management
  Roles can be created, found, changed and deleted by staff with the right access, and bad or anonymous requests are refused.

  @regression
  Scenario: A new role can be created and read back
    Given I am signed in as the QA admin
    When I create a role with a unique code
    Then the role is created
    When I read that role
    Then the role details show the code

  @regression
  Scenario: A role can be found by its code
    Given I am signed in as the QA admin
    And a role with no permissions exists
    When I search the roles for that code
    Then the search finds that role

  @regression
  Scenario: The description of a role can be changed
    Given I am signed in as the QA admin
    And a role with no permissions exists
    When I change the description of that role to "Changed by the QA automation"
    And I read that role
    Then the role details show the description "Changed by the QA automation"

  @regression
  Scenario: A deleted role is gone
    Given I am signed in as the QA admin
    And a role with no permissions exists
    When I delete that role
    Then the delete succeeds
    When I read that role
    Then the item can no longer be found

  @regression @negative
  Scenario: A second role with the same code is refused
    Given I am signed in as the QA admin
    And a role with no permissions exists
    When I create a role with the same code again
    Then the request is refused because the username is already in use

  @smoke @negative @readonly @live
  Scenario: Nobody can create a role without signing in
    When I create a role without signing in
    Then the request is not allowed
