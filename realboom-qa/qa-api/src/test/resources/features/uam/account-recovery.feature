@uam @accounts
Feature: Registration, forgotten passwords and changing a password
  Input the server must refuse is refused, a wrong or missing code never resets a password, and changing a password takes effect at once.

  @regression @negative
  Scenario Outline: Registering with <problem> is refused
    When I register with the name "<name>", mobile "<mobile>" and email "<email>"
    Then the request is refused as invalid

    Examples:
      | problem               | name    | mobile     | email                 |
      | no name               |         | 9876543210 | qa.register@example.com |
      | an invalid email      | QA Test | 9876543210 | not-an-email          |
      | an invalid mobile     | QA Test | 12         | qa.register@example.com |

  @regression @negative
  Scenario: A wrong code does not reset the password
    Given I am signed in as the QA admin
    And an active user exists
    When I reset the password of that user with the code "000000"
    Then the request is refused without changing anything
    When that user signs in
    Then the sign-in succeeds with a token

  @regression @negative
  Scenario: A new password that is too short is refused
    Given I am signed in as the QA admin
    And an active user exists
    When I reset the password of that user with a new password of "short"
    Then the request is refused as invalid

  @regression @negative
  Scenario: Changing a password with the wrong old password is refused
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    And I change my password giving the old password "Definitely-Wrong-1!"
    Then the request is refused without changing anything

  @regression
  Scenario: A changed password works at once and the old one stops working
    Given I am signed in as the QA admin
    And an active user exists
    When that user signs in
    And I change my password to a new one
    Then the password is changed
    When that user signs in with the old password
    Then the sign-in is refused
    When that user signs in with the new password
    Then the sign-in succeeds with a token
