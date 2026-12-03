/// Widget keys of the login screen's two sign-in fields. Distinct keys make the phone and email fields separate text
/// fields, so switching between them gives the right keyboard (numeric / email) instead of reusing the old one.
class LoginFieldKeys {
  const LoginFieldKeys._();

  static const String mobile = 'login-mobile-field';
  static const String email = 'login-email-field';
}

/// Widget keys of the OTP screen.
class OtpScreenKeys {
  const OtpScreenKeys._();

  static const String verifyButton = 'otp-verify-button';
}
