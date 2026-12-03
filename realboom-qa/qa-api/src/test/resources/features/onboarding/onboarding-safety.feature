@onboarding @security
Feature: Only staff review and set up onboarding, while the public form stays open
  Everything here goes through the gateway, like the apps do. Nothing approves, rejects or changes an onboarding or a schema.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                       |
      | /api/v1/onboarding/admin/onboarding-reviews                |
      | /api/v1/onboarding/admin/onboarding-types                  |
      | /api/v1/onboarding/admin/onboarding-types/driver/schemas   |

  @smoke @negative @readonly @live
  Scenario: The review list refuses a forged token
    When I call GET "/api/v1/onboarding/admin/onboarding-reviews" on the gateway service with a forged token
    Then the request is refused as unauthorized

  # The sign-up form of a type is public on purpose (a new person has no account yet).
  @regression @readonly
  Scenario: The public sign-up form can be read without signing in
    When I call GET "/api/v1/onboarding/driver/active-schema" on the gateway service without a token
    Then the request is accepted or reports that no profile exists yet

  @regression @negative
  Scenario Outline: The changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                       |
      | /api/v1/onboarding/admin/onboarding-types                  |
      | /api/v1/onboarding/admin/onboarding-types/driver/schemas   |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                                       |
      | /api/v1/onboarding/admin/onboarding-types                  |
      | /api/v1/onboarding/admin/onboarding-types/driver/schemas   |

  @regression @readonly
  Scenario Outline: The QA admin can read <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with my token
    Then the request is accepted

    Examples:
      | path                                         |
      | /api/v1/onboarding/admin/onboarding-types    |
      | /api/v1/onboarding/admin/onboarding-reviews  |

  @regression @security @readonly
  Scenario Outline: A customer cannot use the onboarding staff area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                         |
      | /api/v1/onboarding/admin/onboarding-types    |
      | /api/v1/onboarding/admin/onboarding-reviews  |
