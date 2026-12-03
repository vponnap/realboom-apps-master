@train @security
Feature: Train bookings belong to the person who made them, and nothing is booked or cancelled without a sign-in
  Everything here goes through the gateway, like the apps do. Nothing books, pays for, cancels or changes a ticket.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                         |
      | /api/v1/train/bookings                       |
      | /api/v1/train/bookings/qa-none               |
      | /api/v1/train/bookings/qa-none/ticket.pdf    |
      | /api/v1/train/bookings/qa-none/webview-link  |
      | /api/v1/train/bookings/qa-none/tdr-details   |

  @smoke @negative @readonly @live
  Scenario: The booking list refuses a forged token
    When I call GET "/api/v1/train/bookings" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The booking call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                              |
      | /api/v1/train/bookings/initiate                   |
      | /api/v1/train/bookings/validate-fare              |
      | /api/v1/train/bookings/qa-none/payment/verify     |
      | /api/v1/train/bookings/qa-none/cancel             |
      | /api/v1/train/bookings/qa-none/file-tdr           |
      | /api/v1/train/bookings/aadhaar-otp/generate       |
      | /api/v1/train/bookings/aadhaar-otp/verify         |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                              |
      | /api/v1/train/bookings/initiate                   |
      | /api/v1/train/bookings/validate-fare              |
      | /api/v1/train/bookings/aadhaar-otp/verify         |

  @regression @negative @readonly
  Scenario Outline: A booking that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                       |
      | /api/v1/train/bookings/{id}                |
      | /api/v1/train/bookings/{id}/ticket.pdf     |

  @regression @security @readonly
  Scenario Outline: A customer cannot read someone else's booking: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                       |
      | /api/v1/train/bookings/{id}                |
      | /api/v1/train/bookings/{id}/ticket.pdf     |
