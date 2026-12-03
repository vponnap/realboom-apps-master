@ride @security
Feature: Rides can only be seen and changed by the people in them, and internal routes stay internal
  Everything here goes through the gateway, like the apps do. Nothing creates or changes a ride.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                     |
      | /api/v1/ride/rides/active                |
      | /api/v1/ride/rides/history               |
      | /api/v1/ride/rides/scheduled             |
      | /api/v1/ride/rides/qa-none               |
      | /api/v1/ride/rides/qa-none/chat          |
      | /api/v1/ride/sos                         |
      | /api/v1/ride/sos/search                  |
      | /api/v1/internal/admin/rides             |
      | /api/v1/internal/admin/rides/qa-none     |

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a forged token
    When I call GET "<path>" on the gateway service with a forged token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/ride/rides/active         |
      | /api/v1/internal/admin/rides      |

  @regression @negative
  Scenario Outline: The ride-changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                       |
      | /api/v1/ride/rides                         |
      | /api/v1/ride/rides/scheduled               |
      | /api/v1/ride/rides/qa-none/cancel          |
      | /api/v1/ride/rides/qa-none/accept          |
      | /api/v1/ride/rides/qa-none/start           |
      | /api/v1/ride/rides/qa-none/complete        |
      | /api/v1/ride/rides/qa-none/sos             |
      | /api/v1/ride/rides/qa-none/confirm-cash    |
      | /api/v1/ride/rides/qa-none/location        |

  @regression @negative @readonly
  Scenario Outline: A ride that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                    |
      | /api/v1/ride/rides/{id}                 |
      | /api/v1/ride/rides/{id}/chat            |
      | /api/v1/ride/sos/{id}                   |

  @regression @security @readonly
  Scenario Outline: A customer cannot read someone else's ride or the staff area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                    |
      | /api/v1/ride/rides/{id}                 |
      | /api/v1/ride/sos/{id}                   |
      | /api/v1/internal/admin/rides/{id}       |

  @regression @security @readonly
  Scenario: A customer cannot use the internal admin ride list
    Given I am signed in as customer A
    When I call GET "/api/v1/internal/admin/rides" on the gateway service with my token
    Then the request is refused as unauthorized
