@ui @staff @uam
Feature: Access management screens
  A signed-in admin can open the users, roles and organizations screens.

  @regression @readonly @live
  Scenario Outline: The QA admin can open the <screen> screen
    Given I am signed in to the staff portal as the QA admin
    When I open the staff portal page "<path>"
    Then the page shows "<text>"

    Examples:
      | screen        | path                              | text          |
      | users         | /access-management/users          | users         |
      | roles         | /access-management/roles          | roles         |
      | organizations | /access-management/organizations  | organization  |
