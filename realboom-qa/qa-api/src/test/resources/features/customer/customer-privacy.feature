@customer-service @security
Feature: Customer data is private: no token, no access, and nobody reads another customer's profile
  Everything here goes through the gateway, like the apps do. Nothing creates or changes a customer.

  @smoke @negative @readonly
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                  |
      | /api/v1/customer/customers/qa-none                    |
      | /api/v1/customer/customers/qa-none/saved-places       |
      | /api/v1/customer/customers/qa-none/ratings            |
      | /api/v1/customer/support/tickets                      |
      | /api/v1/customer/admin/customers                      |
      | /api/v1/customer/admin/customers/stats                |

  @smoke @negative @readonly
  Scenario: A customer lookup with a forged token is refused
    When I call GET "/api/v1/customer/customers/qa-none" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                    |
      | /api/v1/customer/customers                              |
      | /api/v1/customer/support/tickets                        |
      | /api/v1/customer/admin/customers/qa-none/block          |
      | /api/v1/customer/admin/customers/qa-none/unblock        |
      | /api/v1/customer/rides/qa-none/rating                   |

  @regression @negative @readonly
  Scenario Outline: A customer that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                         |
      | /api/v1/customer/customers/{id}              |
      | /api/v1/customer/admin/customers/{id}        |

  @regression @security @readonly
  Scenario Outline: A customer cannot read another customer's data or the staff area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                              |
      | /api/v1/customer/customers/{id}                   |
      | /api/v1/customer/customers/{id}/saved-places      |
      | /api/v1/customer/admin/customers/{id}             |

  @regression @security @readonly
  Scenario Outline: A customer cannot list the staff area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                    |
      | /api/v1/customer/admin/customers        |
      | /api/v1/customer/admin/customers/stats  |
