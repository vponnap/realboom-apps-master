/// An organization open for public self-signup, as returned by Rider_UAM's
/// `GET /identity/auth/signup-organizations`. Only the public [code] and
/// display [name] exist on purpose: the internal tenant id is never sent to,
/// or accepted from, a client.
class SignupOrganization {
  const SignupOrganization({required this.code, required this.name});

  final String code;
  final String name;

  factory SignupOrganization.fromJson(Map<String, dynamic> json) {
    final code = json['code']?.toString() ?? '';
    final name = json['name']?.toString() ?? '';
    return SignupOrganization(code: code, name: name.isEmpty ? code : name);
  }

  @override
  bool operator ==(Object other) =>
      other is SignupOrganization && other.code == code && other.name == name;

  @override
  int get hashCode => Object.hash(code, name);
}

/// Wire constants for the organization choice at self-signup.
abstract final class SignupOrganizationApi {
  static const String listPath = '/identity/auth/signup-organizations';
  static const String applicationCodeParam = 'applicationCode';
  static const String organizationCodeField = 'organizationCode';

  /// Start of the onboarding service's 400 message when more than one
  /// organization is eligible and the request carried no code.
  static const String codeRequiredMessagePrefix =
      'organizationCode is required';
}
