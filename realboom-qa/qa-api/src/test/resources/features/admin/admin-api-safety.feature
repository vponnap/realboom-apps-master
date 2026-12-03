@admin @security
Feature: The admin API is for staff only: no token, no data, and no new admins from nobody
  Everything here goes through the gateway, like the apps do. Nothing creates or changes an admin user, driver or payout.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                  |
      | /api/v1/admin/admin-users             |
      | /api/v1/admin/audit-logs              |
      | /api/v1/admin/drivers                 |
      | /api/v1/admin/drivers/pending         |
      | /api/v1/admin/payouts                 |
      | /api/v1/admin/disputes                |
      | /api/v1/admin/analytics/summary       |
      | /api/v1/admin/analytics/export        |

  @smoke @negative @readonly @live
  Scenario: The admin user list refuses a forged token
    When I call GET "/api/v1/admin/admin-users" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                              |
      | /api/v1/admin/admin-users                         |
      | /api/v1/admin/admin-users/qa-none/toggle-status   |
      | /api/v1/admin/drivers/qa-none/approve             |

  @regression @negative
  Scenario: An empty request to create an admin user is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "/api/v1/admin/admin-users" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

  @regression @readonly
  Scenario Outline: The QA admin can read <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with my token
    Then the request is accepted

    Examples:
      | path                                  |
      | /api/v1/admin/admin-users             |
      | /api/v1/admin/analytics/summary       |

  @regression @negative @readonly
  Scenario: An admin user that does not exist is not found or exposed
    Given I am signed in as the QA admin
    When I call GET "/api/v1/admin/admin-users/{id}" on the gateway service with an id that does not exist
    Then the data is not exposed

  @regression @security @readonly
  Scenario Outline: A customer cannot read the admin area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                  |
      | /api/v1/admin/admin-users             |
      | /api/v1/admin/drivers                 |
      | /api/v1/admin/payouts                 |
      | /api/v1/admin/analytics/summary       |

  @regression @security
  Scenario: A customer cannot create an admin user
    Given I am signed in as customer A
    When I send POST "/api/v1/admin/admin-users" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized
