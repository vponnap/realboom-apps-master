@platform @matrix @security
Feature: The whole privilege catalog is enforced
  Every endpoint of the privilege catalog (about 850) is called through the gateway. Anonymous callers and a signed-in user whose role has
  no permissions must be refused on all of them, and unknown ids must give a clean "not found". The wrong answers are listed together.
  These calls use an id that does not exist and an empty body, but they include writes (POST, PUT, DELETE): run them on the dev copy,
  never with TAGS=@readonly on the live addresses.

  @regression @negative
  Scenario: Every endpoint refuses a caller who is not signed in
    When I call every endpoint of the privilege catalog without a token
    Then no endpoint behaved wrongly in the privilege catalog

  @regression @negative
  Scenario: Every endpoint refuses a user whose role has no permissions
    Given I am signed in as the QA admin
    And a role with no permissions exists
    And a user with that role exists
    When that user signs in
    And I call every endpoint of the privilege catalog as that user
    Then no endpoint behaved wrongly in the privilege catalog

  @regression
  Scenario: Unknown ids give a clean answer, not a crash
    Given I am signed in as the QA admin
    When I call every read endpoint that takes an id, with an id that does not exist, as the QA admin
    Then no endpoint behaved wrongly in the privilege catalog
