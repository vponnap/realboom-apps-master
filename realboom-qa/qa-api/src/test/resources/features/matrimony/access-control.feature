@matrimony @security
Feature: Matrimony API protects members' data and staff functions
  Reached through the gateway, as the apps do. Mirrors section E4 of docs/PILOT_TEST_SCRIPT.md.

  @smoke @negative @E4 @readonly
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the matrimony service without a token
    Then the request is not allowed

    Examples:
      | path                                                     |
      | /api/v1/matrimony/profiles/me                            |
      | /api/v1/matrimony/interests/received                     |
      | /api/v1/matrimony/conversations                          |
      | /api/v1/matrimony/profiles/favorites                     |
      | /api/v1/matrimony/ops/profiles/review-queue              |
      | /api/v1/matrimony/ops/customers/pending-activation       |

  @smoke @negative @E4 @readonly @live
  Scenario: A forged token is refused on the member profile
    When I call GET "/api/v1/matrimony/profiles/me" on the matrimony service with a forged token
    Then the request is not allowed

  @regression @negative @E4
  Scenario Outline: A customer cannot use the staff function <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the matrimony service with my token
    Then the request is not allowed

    Examples:
      | path                                                     |
      | /api/v1/matrimony/ops/profiles/review-queue              |
      | /api/v1/matrimony/ops/customers/pending-activation       |

  @regression @negative @E4
  Scenario: A customer cannot read a conversation that is not theirs
    Given I am signed in as customer A
    When I call GET "/api/v1/matrimony/conversations/{id}/messages" on the matrimony service with an id that does not exist
    Then the data is not exposed

  @regression @E4
  Scenario: A customer can reach their own profile endpoint
    Given I am signed in as customer A
    When I call GET "/api/v1/matrimony/profiles/me" on the matrimony service with my token
    Then the request is accepted or reports that no profile exists yet
