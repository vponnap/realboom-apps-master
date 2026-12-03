@matrimony @ops
Feature: Ops portal data is for staff only
  Read-only checks of the lists the ops portal shows. A staff (admin) account can open them; a customer or a visitor cannot.
  Changing things (approve, reject, activate) is added once test customers can be created on demand.

  @regression @readonly
  Scenario Outline: Staff can open <path>
    Given I am signed in as the QA admin
    When I call GET "<path>" on the matrimony service with my token
    Then the request is accepted

    Examples:
      | path                                                |
      | /api/v1/matrimony/ops/profiles/review-queue         |
      | /api/v1/matrimony/ops/customers/pending-activation  |
      | /api/v1/matrimony/ops/subscription-plans            |
      | /api/v1/matrimony/ops/credit-packs                  |
      | /api/v1/matrimony/ops/reports                       |
      | /api/v1/matrimony/ops/agents                        |
      | /api/v1/matrimony/ops/success-stories/review-queue  |
      | /api/v1/matrimony/ops/analytics/summary             |
      | /api/v1/matrimony/ops/config/options                |

  @smoke @negative @E4 @readonly @live
  Scenario Outline: A visitor cannot open <path>
    When I call GET "<path>" on the matrimony service without a token
    Then the request is not allowed

    Examples:
      | path                                                |
      | /api/v1/matrimony/ops/subscription-plans            |
      | /api/v1/matrimony/ops/credit-packs                  |
      | /api/v1/matrimony/ops/reports                       |
      | /api/v1/matrimony/ops/agents                        |
      | /api/v1/matrimony/ops/success-stories/review-queue  |
      | /api/v1/matrimony/ops/analytics/summary             |
      | /api/v1/matrimony/ops/config/options                |

  @regression @negative @E4
  Scenario Outline: A customer cannot open <path>
    Given I am signed in as customer A
    When I call GET "<path>" on the matrimony service with my token
    Then the request is not allowed

    Examples:
      | path                                                |
      | /api/v1/matrimony/ops/subscription-plans            |
      | /api/v1/matrimony/ops/credit-packs                  |
      | /api/v1/matrimony/ops/reports                       |
      | /api/v1/matrimony/ops/agents                        |
      | /api/v1/matrimony/ops/success-stories/review-queue  |
      | /api/v1/matrimony/ops/analytics/summary             |
      | /api/v1/matrimony/ops/config/options                |
