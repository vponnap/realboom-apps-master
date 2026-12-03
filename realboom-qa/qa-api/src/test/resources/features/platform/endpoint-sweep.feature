@platform @sweep @security
Feature: Every read-only endpoint of the platform is protected and reachable
  All the list and read endpoints in the privilege catalog are called through the gateway: without a token every one must refuse, and
  as the QA admin every one must answer (not be refused, missing or crashing). The broken ones are listed together at the end.

  @smoke @negative @readonly @live
  Scenario: No read-only endpoint answers without a token
    When I call every read-only endpoint through the gateway without a token
    Then no endpoint behaved wrongly

  @regression @readonly
  Scenario: The QA admin can reach every read-only endpoint
    Given I am signed in as the QA admin
    When I call every read-only endpoint through the gateway as the QA admin
    Then no endpoint behaved wrongly
