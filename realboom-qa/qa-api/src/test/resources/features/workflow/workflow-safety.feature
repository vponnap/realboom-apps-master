@workflow @security
Feature: Workflows, tasks and definitions need a sign-in, and only the right people change them
  Everything here goes through the gateway, like the apps do. Nothing starts a process or changes a task or a definition.

  @smoke @negative @readonly @live
  Scenario Outline: <path> refuses a request with no token
    When I call GET "<path>" on the gateway service without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                         |
      | /api/v1/workflow/tasks                       |
      | /api/v1/workflow/definitions                 |
      | /api/v1/workflow/definitions/qa-none         |
      | /api/v1/workflow/instances/qa-none           |
      | /api/v1/workflow/instances/qa-none/timeline  |
      | /api/v1/workflow/reports/summary             |
      | /api/v1/workflow/tasks/qa-none/comments      |

  @smoke @negative @readonly @live
  Scenario: The task list refuses a forged token
    When I call GET "/api/v1/workflow/tasks" on the gateway service with a forged token
    Then the request is refused as unauthorized

  @regression @negative
  Scenario Outline: The changing call <path> refuses a request with no token
    When I send POST "<path>" on the gateway service with no body fields without a token
    Then the request is refused as unauthorized

    Examples:
      | path                                              |
      | /api/v1/workflow/processes/qa-none/instances      |
      | /api/v1/workflow/tasks/qa-none/claim              |
      | /api/v1/workflow/tasks/qa-none/release            |
      | /api/v1/workflow/tasks/qa-none/reassign           |
      | /api/v1/workflow/tasks/qa-none/comments           |
      | /api/v1/workflow/definitions                      |
      | /api/v1/workflow/definitions/validate             |

  @regression @negative
  Scenario Outline: An empty request to <path> is refused even for the QA admin
    Given I am signed in as the QA admin
    When I send POST "<path>" on the gateway service with no body fields as the QA admin
    Then the request is refused without changing anything

    Examples:
      | path                                  |
      | /api/v1/workflow/definitions          |
      | /api/v1/workflow/definitions/validate |

  @regression @readonly
  Scenario Outline: The QA admin can read <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with my token
    Then the request is accepted

    Examples:
      | path                                  |
      | /api/v1/workflow/definitions          |
      | /api/v1/workflow/tasks                |

  @regression @negative @readonly
  Scenario Outline: A process or definition that does not exist is not found or exposed: <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the gateway service with an id that does not exist
    Then the data is not exposed

    Examples:
      | path                                          |
      | /api/v1/workflow/instances/{id}               |
      | /api/v1/workflow/instances/{id}/timeline      |
      | /api/v1/workflow/definitions/{id}             |

  @regression @security
  Scenario Outline: A customer cannot define or run workflows: <path>
    Given I am signed in as customer A
    When I send POST "<path>" on the gateway service with no body fields with my token
    Then the request is refused as unauthorized

    Examples:
      | path                                          |
      | /api/v1/workflow/definitions                  |
      | /api/v1/workflow/processes/qa-none/instances  |
