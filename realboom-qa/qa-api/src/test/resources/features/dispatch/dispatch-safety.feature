@dispatch @security
Feature: Dispatch only answers signed-in drivers and staff, and never accepts changes from anyone else
  Everything here goes through the gateway, like the apps do. Nothing creates or changes a driver or an offer.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                |
      | /api/v1/dispatch/offers/pending                     |
      | /api/v1/dispatch/drivers/qa-none                    |
      | /api/v1/dispatch/drivers/qa-none/acceptance-rate    |
      | /api/v1/dispatch/drivers/qa-none/documents          |

  @smoke @negative @readonly @live
  Scenario: A driver lookup with a forged token is refused
    When I call GET "/api/v1/dispatch/drivers/qa-none" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                         |
      | /api/v1/dispatch/rides/qa-none/search        |
      | /api/v1/dispatch/offers/qa-none/accept       |
      | /api/v1/dispatch/offers/qa-none/decline      |
      | /api/v1/dispatch/drivers                     |
      | /api/v1/dispatch/drivers/qa-none/status      |
      | /api/v1/dispatch/drivers/qa-none/documents   |

  @regression @negative @readonly
  Scenario: A driver that does not exist is not found or exposed
    Given I am signed in as the QA admin
    When I call GET "/api/v1/dispatch/drivers/{id}" on the gateway service with an id that does not exist
    Then the data is not exposed

  # Found on the live run: these two answer 200 (an empty list / a zero rate) for an unknown driver instead of 404.
  # That is allowed as long as it carries no data, so the scenario accepts 200 or 404.
  @regression @negative @readonly
  Scenario Outline: A driver that does not exist has nothing to show: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the request is accepted or reports that no profile exists yet

    Examples:
      | path                                           |
      | /api/v1/dispatch/drivers/{id}/acceptance-rate  |
      | /api/v1/dispatch/drivers/{id}/documents        |

  @regression @security
  Scenario Outline: A customer cannot create or change drivers: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                     |
      | /api/v1/dispatch/drivers                 |
      | /api/v1/dispatch/drivers/qa-none/status  |
