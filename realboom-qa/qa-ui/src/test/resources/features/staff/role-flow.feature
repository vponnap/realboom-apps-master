@ui @staff @flows
Feature: Create a role on the staff portal
  An admin creates a role on the new-role page; it is saved and exists on the server. An empty form cannot be saved.

  @regression
  Scenario: The QA admin creates a role
    Given I am signed in to the staff portal as the QA admin
    When I open the new role form
    And I enter a unique role code and the name "QA created on screen"
    And I save the role
    Then I am back on the list of roles
    And the role exists on the server

  @regression @negative
  Scenario: A role cannot be saved without a code
    Given I am signed in to the staff portal as the QA admin
    When I open the new role form
    Then the save button is disabled
