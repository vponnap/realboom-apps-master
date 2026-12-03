@ui @customer
Feature: Customer web app opens

  @smoke @readonly @live
  Scenario: The customer app loads
    Given I open the customer web app
    When the page has finished loading
    Then the app shows a page, not an error
