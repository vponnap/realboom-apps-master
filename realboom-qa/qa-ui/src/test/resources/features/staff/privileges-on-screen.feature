@ui @staff @privileges @security
Feature: Staff portal buttons follow the privileges
  A person who may only view roles and users sees the lists but no button to create, change or delete. The QA admin sees them.

  @regression @negative
  Scenario Outline: A view-only user sees no create or change buttons on the <screen> screen
    Given a staff user whose role may only view roles and users exists
    When I sign in to the staff portal as that view-only user
    And I open the staff portal page "<path>"
    Then the page is not the sign-in page
    And the page shows a list but no button to create anything
    And no row has more than <allowed> action buttons

    Examples:
      | screen | path                      | allowed |
      | roles  | /access-management/roles  | 0       |
      | users  | /access-management/users  | 1       |

  @regression @readonly @live
  Scenario Outline: The QA admin sees the create button on the <screen> screen
    Given I am signed in to the staff portal as the QA admin
    When I open the staff portal page "<path>"
    Then the page offers a button to create something

    Examples:
      | screen | path                      |
      | roles  | /access-management/roles  |
      | users  | /access-management/users  |
