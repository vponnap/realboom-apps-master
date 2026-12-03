@search @security
Feature: Search only answers signed-in users and never exposes an index record by guessing its key
  Everything here goes through the gateway, like the apps do. Nothing is indexed or removed.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/search                    |
      | /api/v1/search/REPORT/qa-none     |

  @smoke @negative @readonly @live
  Scenario: A search with a forged token is refused
    When I call GET "/api/v1/search" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The report search <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                              |
      | /api/v1/search/elastic/report/getall              |
      | /api/v1/search/elastic/report-configuration/getall |
      | /api/v1/search/elastic/report-audit-log/getall    |
      | /api/v1/search/elastic/report-merchant/getall     |

  @regression @negative @readonly
  Scenario: A record that does not exist is not found or exposed
    Given I am signed in as the QA admin
    When I call GET "/api/v1/search/REPORT/{id}" on the gateway service with an id that does not exist
    Then the data is not exposed

  @regression @security
  Scenario Outline: A customer cannot search the staff report indexes: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                              |
      | /api/v1/search/elastic/report/getall              |
      | /api/v1/search/elastic/report-audit-log/getall    |
