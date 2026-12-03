@location @security
Feature: Driver locations and map lookups need a sign-in, and a driver's position is never exposed to anyone
  Everything here goes through the gateway, like the apps do. Nothing records or removes a driver's position.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                        |
      | /api/v1/location/drivers/qa-none            |
      | /api/v1/location/drivers/nearby             |
      | /api/v1/location/drivers/live               |
      | /api/v1/location/geocode                    |

  @smoke @negative @readonly @live
  Scenario: A driver position lookup with a forged token is refused
    When I call GET "/api/v1/location/drivers/qa-none" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                         |
      | /api/v1/location/drivers/qa-none/ping        |
      | /api/v1/location/geocode                     |
      | /api/v1/location/reverse-geocode             |
      | /api/v1/location/route                       |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                         |
      | /api/v1/location/drivers/qa-none/ping        |
      | /api/v1/location/route                       |

  @regression @negative @readonly
  Scenario: A driver that does not exist has no position to read
    Given I am signed in as the QA admin
    When I call GET "/api/v1/location/drivers/{id}" on the gateway service with an id that does not exist
    Then the data is not exposed

  @regression @security @readonly
  Scenario Outline: A customer cannot read where drivers are: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/location/drivers/live     |
