@config @security
Feature: Platform settings, content and QA results are staff-only to change, and need a sign-in to read
  Everything here goes through the gateway, like the apps do. Nothing creates or changes a setting, city, banner, FAQ or QA run.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/config/settings           |
      | /api/v1/config/cities             |
      | /api/v1/config/banners            |
      | /api/v1/config/faqs               |
      | /api/v1/config/app-versions       |
      | /api/v1/config/coverage/runs      |
      | /api/v1/config/qa/runs            |
      | /api/v1/config/qa/documents       |

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a forged token
    When I call GET "<path>" on the gateway service with a forged token
    Then the request is refused as unauthorized

    Examples:
      | path                         |
      | /api/v1/config/settings      |
      | /api/v1/config/qa/runs       |

  @regression @negative
  Scenario Outline: The changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/config/cities             |
      | /api/v1/config/banners            |
      | /api/v1/config/faqs               |
      | /api/v1/config/coverage/runs      |
      | /api/v1/config/qa/runs            |
      | /api/v1/config/qa/documents       |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                              |
      | /api/v1/config/cities             |
      | /api/v1/config/banners            |
      | /api/v1/config/faqs               |
      | /api/v1/config/qa/runs            |
      | /api/v1/config/qa/documents       |

  @regression @readonly
  Scenario Outline: The QA admin can read <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with my token
    Then the request is accepted

    Examples:
      | path                              |
      | /api/v1/config/settings           |
      | /api/v1/config/qa/runs            |
      | /api/v1/config/qa/documents       |

  @regression @negative @readonly
  Scenario Outline: A record that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                 |
      | /api/v1/config/cities/{id}           |
      | /api/v1/config/banners/{id}          |
      | /api/v1/config/qa/runs/{id}          |
      | /api/v1/config/qa/documents/{id}     |

  @regression @security
  Scenario Outline: A customer cannot change content or read QA results: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/config/cities             |
      | /api/v1/config/banners            |
      | /api/v1/config/qa/runs            |
      | /api/v1/config/qa/documents       |

  @regression @security @readonly
  Scenario Outline: A customer cannot read the staff-only area: <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the gateway service with my token
    Then the request is refused as unauthorized

    Examples:
      | path                              |
      | /api/v1/config/qa/runs            |
      | /api/v1/config/qa/documents       |
      | /api/v1/config/coverage/runs      |
