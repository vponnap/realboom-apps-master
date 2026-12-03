@ui @staff @uam
Feature: Staff portal sign-in
  Staff sign in on the portal's sign-in screen; visitors, wrong passwords and incomplete forms never get in.

  @smoke @readonly @live
  Scenario: The sign-in screen is shown
    Given I open the staff sign-in page
    Then the sign-in form asks for an identifier and a password

  @smoke @negative @readonly @live
  Scenario: The sign-in button stays disabled on an empty form
    Given I open the staff sign-in page
    Then the sign-in button is disabled until the form is filled in

  @smoke @negative @readonly @live
  Scenario: A visitor who opens a staff page is sent to sign in
    Given I open the staff portal page "/today" without signing in
    Then I am sent to the sign-in page

  @regression @negative @readonly
  Scenario: A wrong password does not sign anyone in
    Given I open the staff sign-in page
    When I sign in to the staff portal as "not.a.real.user@example.com" with password "Wrong-Password-1!"
    Then I stay on the sign-in page

  @smoke @readonly @live
  Scenario: The forgot password link opens the reset page
    Given I open the staff sign-in page
    When I choose to reset a forgotten password
    Then I am taken to the forgot password page

  @regression @readonly @live
  Scenario: The QA admin can sign in
    Given I open the staff sign-in page
    When I sign in to the staff portal with the QA admin account
    Then I am taken to the staff portal home
