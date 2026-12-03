@payment @security
Feature: Payments refuse anyone who is not allowed and never trust an unsigned webhook
  Everything here goes through the gateway, like the apps do. Nothing creates a payment or changes a balance.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                |
      | /api/v1/payment/payments/qa-none                    |
      | /api/v1/payment/wallet/qa-none/balance              |
      | /api/v1/payment/wallet/topup/qa-none                |
      | /api/v1/payment/drivers/qa-none/earnings            |
      | /api/v1/payment/drivers/qa-none/payouts             |
      | /api/v1/payment/split-fare/qa-none                  |

  @smoke @negative @readonly @live
  Scenario: A payment lookup with a forged token is refused
    When I call GET "/api/v1/payment/payments/qa-none" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The money-moving call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                         |
      | /api/v1/payment/payments                     |
      | /api/v1/payment/wallet/topup                 |
      | /api/v1/payment/split-fare                   |
      | /api/v1/payment/drivers/qa-none/payouts      |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                          |
      | /api/v1/payment/payments      |
      | /api/v1/payment/wallet/topup  |
      | /api/v1/payment/split-fare    |

  # The webhook paths are public on purpose (the payment provider has no token): the signature is the only protection.
  @regression @security @negative @webhook
  Scenario Outline: A webhook signed by nobody we trust is refused: <path>
    When I send a forged webhook to "<path>" on the gateway service
    Then the webhook is not accepted

    Examples:
      | path                                       |
      | /api/v1/payment/payments/webhook           |
      | /api/v1/payment/wallet/topup/webhook       |

  @regression @security @negative @webhook
  Scenario Outline: A webhook with no signature at all is refused: <path>
    When I send a webhook with no signature to "<path>" on the gateway service
    Then the webhook is not accepted

    Examples:
      | path                                       |
      | /api/v1/payment/payments/webhook           |
      | /api/v1/payment/wallet/topup/webhook       |

  @regression @negative @readonly
  Scenario Outline: A payment or top-up that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                     |
      | /api/v1/payment/payments/{id}            |
      | /api/v1/payment/wallet/topup/{id}        |
