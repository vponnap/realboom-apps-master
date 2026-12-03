@uam @users @security
Feature: Security information of a user account
  Staff can look at a user's sessions, devices, sign-in methods and password history, and only when they are signed in. A person's own privileges match their roles.

  @regression
  Scenario Outline: Staff can read the <section> of a user
    Given I am signed in as the QA admin
    And an active user exists
    When I read the <section> of that user
    Then the request is accepted

    Examples:
      | section          |
      | sessions         |
      | devices          |
      | mfa              |
      | login-security   |
      | credentials      |
      | password-history |

  @smoke @negative
  Scenario Outline: The <section> of a user cannot be read without signing in
    Given I am signed in as the QA admin
    And an active user exists
    When I read the <section> of that user without signing in
    Then the request is not allowed

    Examples:
      | section          |
      | sessions         |
      | devices          |
      | mfa              |
      | login-security   |
      | credentials      |
      | password-history |

  @regression @readonly
  Scenario: Staff can read the permission catalog
    Given I am signed in as the QA admin
    When I read the permission catalog
    Then the request is accepted

  @smoke @negative @readonly @live
  Scenario: The permission catalog cannot be read without signing in
    When I read the permission catalog without signing in
    Then the request is not allowed

  @regression
  Scenario: My privileges list what my role allows and nothing more
    Given I am signed in as the QA admin
    And a role that may only view roles exists
    And a user with that role exists
    When that user signs in
    And I read my own privileges
    Then my privileges include ROLE_LIST
    And my privileges do not include ROLE_CREATE
