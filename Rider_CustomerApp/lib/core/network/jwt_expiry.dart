import 'dart:convert';

/// Reads the `exp` claim of a JWT without verifying it (the app only uses it
/// to refresh before the server would refuse the token). Null when the token
/// is not a JWT or carries no numeric `exp`.
DateTime? jwtExpiry(String? token) {
  if (token == null) return null;
  final parts = token.split('.');
  if (parts.length != 3) return null;
  try {
    final payload = jsonDecode(utf8.decode(base64Url.decode(base64Url.normalize(parts[1]))));
    if (payload is! Map) return null;
    final exp = payload['exp'];
    final seconds = exp is num ? exp : num.tryParse(exp?.toString() ?? '');
    if (seconds == null) return null;
    return DateTime.fromMillisecondsSinceEpoch((seconds * 1000).round(), isUtc: true);
  } catch (_) {
    return null;
  }
}

/// True when [token] expires within [margin] of [now] (or already has). A
/// token whose expiry cannot be read is treated as still valid: the server's
/// 401 then drives the refresh.
bool jwtExpiresWithin(String? token, DateTime now, Duration margin) {
  final expiry = jwtExpiry(token);
  if (expiry == null) return false;
  return !expiry.isAfter(now.toUtc().add(margin));
}
