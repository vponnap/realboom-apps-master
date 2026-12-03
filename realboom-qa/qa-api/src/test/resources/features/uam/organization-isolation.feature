@uam @security @tenant
Feature: Organizations keep their data apart
  A role that belongs to one organization must be invisible from another organization.

  @regression @negative
  Scenario: A role from one organization is not visible from another
    Given I am signed in as the QA admin
    And a role with no permissions exists
    And another organization exists
    When I sign in to that organization as the QA admin
    And I list the roles
    Then the role from the first organization is not listed
    When I read the role from the first organization by its id
    Then the data is not exposed
