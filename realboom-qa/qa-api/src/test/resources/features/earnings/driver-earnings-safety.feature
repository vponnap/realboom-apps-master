@driver-earnings @security
Feature: A driver's earnings and payout requests are private
  Everything here goes through the gateway, like the apps do. Nothing calculates an incentive or requests a payout.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                            |
      | /api/v1/driver-earnings/drivers/qa-none/earnings                |
      | /api/v1/driver-earnings/drivers/qa-none/trips-today             |
      | /api/v1/driver-earnings/drivers/qa-none/payments                |
      | /api/v1/driver-earnings/drivers/qa-none/performance             |
      | /api/v1/driver-earnings/drivers/qa-none/incentives              |
      | /api/v1/driver-earnings/drivers/qa-none/payout-requests         |

  @smoke @negative @readonly @live
  Scenario: The earnings lookup refuses a forged token
    When I call GET "/api/v1/driver-earnings/drivers/qa-none/earnings" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The money call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                              |
      | /api/v1/driver-earnings/drivers/qa-none/payout-requests           |
      | /api/v1/driver-earnings/drivers/qa-none/incentives/calculate      |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                                              |
      | /api/v1/driver-earnings/drivers/qa-none/payout-requests           |

  @regression @security @readonly
  Scenario Outline: A customer cannot read a driver's earnings: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                                       |
      | /api/v1/driver-earnings/drivers/qa-none/earnings           |
      | /api/v1/driver-earnings/drivers/qa-none/payout-requests    |
