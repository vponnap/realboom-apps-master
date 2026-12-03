@pricing @security
Feature: Only staff change fares, and bad input never produces a price
  Everything here goes through the gateway, like the apps do. Nothing creates or changes a fare rule or a zone.

  @smoke @negative @readonly @live
  Scenario: The fare rules list refuses a request with no token
    When I call GET "/api/v1/pricing/fare-configs" on the gateway service without a token
    Then the request is refused as unauthorized

  @smoke @negative @readonly @live
  Scenario: The fare rules list refuses a forged token
    When I call GET "/api/v1/pricing/fare-configs" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/pricing/estimate          |
      | /api/v1/pricing/quote/verify      |
      | /api/v1/pricing/promo/validate    |
      | /api/v1/pricing/fare-configs      |
      | /api/v1/pricing/geo-zones         |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                              |
      | /api/v1/pricing/estimate          |
      | /api/v1/pricing/quote/verify      |
      | /api/v1/pricing/promo/validate    |
      | /api/v1/pricing/fare-configs      |
      | /api/v1/pricing/geo-zones         |

  @regression @security
  Scenario Outline: A customer cannot change fares or zones: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/pricing/fare-configs      |
      | /api/v1/pricing/geo-zones         |

  @regression @readonly
  Scenario: The QA admin can read the fare rules
    Given I am signed in as the QA admin
    When I call GET "/api/v1/pricing/fare-configs" on the gateway service with my token
    Then the request is accepted
