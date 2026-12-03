@ui @customer @security
Feature: Customer app member pages need a sign-in
  A visitor who is not signed in can never open a member page: every one sends them to the sign-in page.

  @smoke @negative @readonly @live
  Scenario Outline: A visitor opening <page> is sent to sign in
    When a visitor who is not signed in opens the customer app page "<path>"
    Then the visitor is sent to the customer sign-in page

    Examples:
      | page          | path           |
      | home          | /home          |
      | profile       | /profile       |
      | stories       | /stories       |
      | credits       | /credits       |
      | help          | /help          |
      | settings      | /settings      |
      | notifications | /notifications |
      | messages      | /messages      |
      | interests     | /interests     |

  @smoke @readonly @live
  Scenario: The customer sign-in page shows a form
    When a visitor who is not signed in opens the customer app page "/login"
    Then the customer sign-in page asks for a password
