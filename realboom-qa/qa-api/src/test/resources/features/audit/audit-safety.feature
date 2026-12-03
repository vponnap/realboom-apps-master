@audit @security
Feature: The audit trail can only be read by staff, and its payloads stay protected
  Everything here goes through the gateway, like the apps do. Nothing is written to or removed from the audit trail.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                      |
      | /api/v1/audit/events                      |
      | /api/v1/audit/events/qa-none              |
      | /api/v1/audit/events/qa-none/payload      |
      | /api/v1/audit/events/facets               |
      | /api/v1/audit/events/export               |
      | /api/v1/audit/events/export/payloads      |

  @smoke @negative @readonly @live
  Scenario: The audit events list refuses a forged token
    When I call GET "/api/v1/audit/events" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @readonly
  Scenario Outline: The QA admin can read <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with my token
    Then the request is accepted

    Examples:
      | path                              |
      | /api/v1/audit/events              |
      | /api/v1/audit/events/facets       |

  @regression @negative @readonly
  Scenario Outline: An audit record that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                  |
      | /api/v1/audit/events/{id}             |
      | /api/v1/audit/events/{id}/payload     |

  @regression @security @readonly
  Scenario Outline: A customer cannot read the audit trail: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                      |
      | /api/v1/audit/events                      |
      | /api/v1/audit/events/facets               |
      | /api/v1/audit/events/export               |
      | /api/v1/audit/events/export/payloads      |
