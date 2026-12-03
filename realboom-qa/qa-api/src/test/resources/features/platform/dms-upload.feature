@platform @dms
Feature: DMS accepts only safe uploads from signed-in users

  @smoke @negative @readonly @live
  Scenario: An upload without a token is refused
    When I upload a file named "photo.png" to DMS in category "qa-test" without a token
    Then the request is not allowed

  @regression @negative
  Scenario Outline: A dangerous file type named <file> is refused even when it claims to be a picture
    Given I am signed in as the QA admin
    When I upload a file named "<file>" to DMS in category "qa-test" as the QA admin
    Then the upload is refused

    Examples:
      | file         |
      | setup.exe    |
      | run.sh       |
      | page.html    |
      | shell.php    |
