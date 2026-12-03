@platform @security
Feature: Protected endpoints refuse anyone who is not signed in
  Every service behind the sign-in must refuse a request with no token and a request with a forged token.

  @smoke @negative @readonly @live
  Scenario Outline: <path> on <service> refuses a request with no token
    When I call GET "<path>" on the <service> service without a token
    Then the request is refused as unauthorized

    Examples:
      | service | path                                          |
      | dms     | /api/v1/dms/document-types                    |
      | dms     | /api/v1/dms/documents/metadata                |
      | nms     | /api/v1/nms/in-app/notifications              |
      | nms     | /api/v1/nms/in-app/notifications/unread-count |
      | nms     | /api/v1/nms/events                            |

  @smoke @negative @readonly @live
  Scenario Outline: <path> on <service> refuses a forged token
    When I call GET "<path>" on the <service> service with a forged token
    Then the request is refused as unauthorized

    Examples:
      | service | path                                          |
      | dms     | /api/v1/dms/document-types                    |
      | nms     | /api/v1/nms/in-app/notifications/unread-count |

  # DMS is reached only through the gateway (it rejects a token sent straight to it), so its signed-in case belongs in the gateway tests.
  @regression @readonly
  Scenario Outline: A signed-in staff user can reach <path> on <service>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the <service> service with my token
    Then the request is accepted

    Examples:
      | service | path                                          |
      | nms     | /api/v1/nms/in-app/notifications/unread-count |
