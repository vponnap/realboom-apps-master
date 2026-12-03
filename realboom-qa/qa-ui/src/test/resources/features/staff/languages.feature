@ui @staff @languages
Feature: Staff portal languages
  The sign-in page can be switched into each language, the text really changes, Arabic reads right to left and the choice is kept.

  @regression @readonly @live
  Scenario Outline: The sign-in page switches to <language>
    Given I open the staff sign-in page
    And I remember the sign-in button text
    When I switch the language of the sign-in page to <code>
    Then the page language is <code> and the text direction is <direction>
    And the sign-in button text has changed
    And the page shows no translation keys instead of text

    Examples:
      | language  | code | direction |
      | Hindi     | hi   | ltr       |
      | Tamil     | ta   | ltr       |
      | Telugu    | te   | ltr       |
      | Kannada   | kn   | ltr       |
      | Malayalam | ml   | ltr       |
      | Arabic    | ar   | rtl       |

  @regression @readonly @live
  Scenario: The chosen language is kept after reloading the page
    Given I open the staff sign-in page
    When I switch the language of the sign-in page to ar
    And I reload the page
    Then the page language is ar and the text direction is rtl
