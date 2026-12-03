@uam @otp
Feature: Sign-in code limits
  Asking for codes repeatedly must be limited so nobody can run up SMS costs or flood a phone.

  @regression @negative
  Scenario: A second code request straight after the first is refused
    Given an OTP test phone number is configured
    When I request a sign-in code for the test phone number twice in a row
    Then the second request is refused for asking too soon
