@ui @staff @screens
Feature: Every staff portal screen opens
  Every screen in the sidebar of the staff portal opens for the QA admin: not sent back to sign-in, no error page, no script that
  failed to load. All the broken screens are listed together at the end.

  @regression @readonly @live
  Scenario: Every sidebar screen opens
    Given I am signed in to the staff portal as the QA admin
    When I open every screen of the staff portal sidebar
    Then every one of those screens opened without a problem
