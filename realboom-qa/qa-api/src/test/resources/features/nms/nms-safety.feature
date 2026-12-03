@nms-safety @security
Feature: Notifications can only be sent and read by people who are allowed to
  Everything here goes through the gateway, like the apps do. Nothing sends a notification or a broadcast.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/nms/broadcasts            |
      | /api/v1/nms/logs                  |
      | /api/v1/nms/logs/event            |
      | /api/v1/nms/logs/channel          |
      | /api/v1/nms/logs/range            |

  @regression @negative
  Scenario Outline: The sending call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/nms/notify                |
      | /api/v1/nms/broadcasts            |
      | /api/v1/nms/devices/fcm-token     |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                              |
      | /api/v1/nms/notify                |
      | /api/v1/nms/broadcasts            |

  @regression @negative @readonly
  Scenario: A broadcast that does not exist is not found or exposed
    Given I am signed in as the QA admin
    When I call GET "/api/v1/nms/broadcasts/{id}" on the gateway service with an id that does not exist
    Then the data is not exposed

  @regression @security
  Scenario Outline: A customer cannot send notifications: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/nms/notify                |
      | /api/v1/nms/broadcasts            |

  @regression @security @readonly
  Scenario Outline: A customer cannot read the delivery logs: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/nms/logs                  |
      | /api/v1/nms/broadcasts            |
