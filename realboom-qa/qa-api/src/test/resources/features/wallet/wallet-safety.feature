@wallet @security
Feature: The wallet refuses anyone who is not allowed and never moves money on bad input
  Everything here goes through the gateway, like the apps do. Nothing creates or changes a balance.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                 |
      | /api/v1/wallet/me                    |
      | /api/v1/wallet/me/transactions       |
      | /api/v1/wallet/agent/me              |
      | /api/v1/wallet/admin/overview        |
      | /api/v1/wallet/admin/accounts        |
      | /api/v1/wallet/admin/journals        |
      | /api/v1/wallet/admin/treasury        |
      | /api/v1/wallet/admin/disputes        |

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a forged token
    When I call GET "<path>" on the gateway service with a forged token
    Then the request is refused as unauthorized

    Examples:
      | path                          |
      | /api/v1/wallet/me             |
      | /api/v1/wallet/admin/overview |

  @regression @negative
  Scenario Outline: The money-moving call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                |
      | /api/v1/wallet/admin/grants                         |
      | /api/v1/wallet/admin/adjustments                    |
      | /api/v1/wallet/admin/cash-settlements               |
      | /api/v1/wallet/admin/agents/qa-none/float-topups    |
      | /api/v1/wallet/agent/loads                          |
      | /api/v1/wallet/agent/cash-handovers                 |
      | /api/v1/wallet/me/team/distributions                |

  @regression @negative
  Scenario Outline: An empty money request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                  |
      | /api/v1/wallet/admin/grants           |
      | /api/v1/wallet/admin/adjustments      |
      | /api/v1/wallet/admin/cash-settlements |
      | /api/v1/wallet/agent/loads            |

  @regression @readonly
  Scenario: The QA admin can read the wallet overview
    Given I am signed in as the QA admin
    When I call GET "/api/v1/wallet/admin/overview" on the gateway service with my token
    Then the request is accepted

  @regression @negative @readonly
  Scenario Outline: A record that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                       |
      | /api/v1/wallet/admin/journals/{id}         |
      | /api/v1/wallet/me/transactions/{id}        |

  @regression @security @readonly
  Scenario Outline: A customer cannot read the staff wallet area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/wallet/admin/overview     |
      | /api/v1/wallet/admin/accounts     |
      | /api/v1/wallet/admin/journals     |
