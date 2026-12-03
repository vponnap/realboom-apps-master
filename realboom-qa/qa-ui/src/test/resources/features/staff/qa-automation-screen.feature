@ui @staff @qa-screen
Feature: The QA automation screen shows the results of the automated QA runs
  System > QA automation lists the runs uploaded by Jenkins, a run's failures and the QA documents. It is reachable only when signed in.

  @smoke @negative @readonly @live
  Scenario: The QA automation screen sends a visitor who is not signed in to the sign-in page
    Given I open the staff portal page "/system/qa" without signing in
    Then I am sent to the sign-in page

  @smoke @readonly @live
  Scenario: The QA admin can open the QA automation screen
    Given I am signed in to the staff portal as the QA admin
    When I open the staff portal page "/system/qa"
    Then the page is not the sign-in page
    And the page shows "QA automation"

  @regression @readonly @live
  Scenario Outline: The QA automation screen offers the <section> section
    Given I am signed in to the staff portal as the QA admin
    When I open the staff portal page "/system/qa"
    Then the page shows "<section>"

    Examples:
      | section   |
      | Runs      |
      | Documents |
