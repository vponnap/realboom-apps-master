import 'dart:convert';

/// Reads the `exp` claim of a JWT without verifying it (the server verifies). Display/scheduling use only.
class JwtExpiry {
  const JwtExpiry._();

  /// When [token] expires (UTC), or null when it is not a JWT or carries no numeric `exp`.
  static DateTime? of(String token) {
    final parts = token.split('.');
    if (parts.length != 3) return null;
    try {
      final payload = jsonDecode(utf8.decode(base64Url.decode(base64Url.normalize(parts[1]))));
      if (payload is! Map) return null;
      final exp = payload['exp'];
      if (exp is! num) return null;
      return DateTime.fromMillisecondsSinceEpoch((exp * 1000).toInt(), isUtc: true);
    } catch (_) {
      return null;
    }
  }
}
