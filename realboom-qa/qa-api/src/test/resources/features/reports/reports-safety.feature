@reports @security
Feature: The reports service answers only signed-in staff and never changes its setup for anyone else
  The reports endpoints are POST calls, even for reading. Everything here goes through the gateway, like the apps do.
  Nothing creates, changes or deletes a report setting, and nothing connects to a database.

  @smoke @negative
  Scenario Outline: <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                       |
      | /api/v1/reports/stats/count                                |
      | /api/v1/reports/stats/analytics                            |
      | /api/v1/reports/stats/active-products                      |
      | /api/v1/reports/merchant/getAll                            |
      | /api/v1/reports/custom-field-config/inq                    |
      | /api/v1/reports/system-configuration/inq                   |

  @regression @negative
  Scenario Outline: The setup-changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                                              |
      | /api/v1/reports/system-configuration/create                       |
      | /api/v1/reports/system-configuration/update                       |
      | /api/v1/reports/system-configuration/delete                       |
      | /api/v1/reports/system-configuration/test-mongo-connection        |
      | /api/v1/reports/system-configuration/validate-cloud-storage       |
      | /api/v1/reports/custom-field-config/create                        |
      | /api/v1/reports/custom-field-config/update                        |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                                |
      | /api/v1/reports/system-configuration/create         |
      | /api/v1/reports/system-configuration/update         |
      | /api/v1/reports/custom-field-config/create          |
      | /api/v1/reports/custom-field-config/update          |

  @regression @security
  Scenario Outline: A customer cannot use the reports service: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                                |
      | /api/v1/reports/stats/count                         |
      | /api/v1/reports/system-configuration/inq            |
      | /api/v1/reports/system-configuration/create         |
      | /api/v1/reports/merchant/getAll                     |
