@uam @security @privileges
Feature: Access follows the role's privileges
  What a signed-in person may do is decided only by the privileges of their roles, enforced at the gateway. A View-only role must never be able to change anything.

  @regression @negative
  Scenario: A user whose role has no permissions cannot list roles
    Given I am signed in as the QA admin
    And a role with no permissions exists
    And a user with that role exists
    When that user signs in
    And I list the roles through the gateway
    Then the request is forbidden

  @regression
  Scenario: A user whose role may view roles can list them
    Given I am signed in as the QA admin
    And a role that may only view roles exists
    And a user with that role exists
    When that user signs in
    And I list the roles through the gateway
    Then the request is accepted

  @regression @negative
  Scenario: A user whose role may only view roles cannot create one
    Given I am signed in as the QA admin
    And a role that may only view roles exists
    And a user with that role exists
    When that user signs in
    And I create a role through the gateway
    Then the request is forbidden
