@ui @customer
Feature: Terms, Privacy and the consent notice
  Members must be able to read the Terms and Privacy Policy before they sign up (pilot test A3).

  @smoke @A3 @readonly @live
  Scenario: The login page links to the Terms and the Privacy Policy
    Given I open the customer web app page "/login"
    Then the page offers a link to the terms page
    And the page offers a link to the privacy page

  @smoke @A3 @readonly @live
  Scenario Outline: The <page> page opens without signing in
    Given I open the customer web app page "/legal/<page>"
    Then the page has a heading and readable content

    Examples:
      | page    |
      | terms   |
      | privacy |

  # Fails on purpose until the company and grievance-officer details are filled in the branding JSON.
  @pilot-gate @A3 @readonly @live
  Scenario Outline: The <page> page has no placeholder text left
    Given I open the customer web app page "/legal/<page>"
    Then the page has no unfilled placeholders such as [Company name]

    Examples:
      | page    |
      | terms   |
      | privacy |
