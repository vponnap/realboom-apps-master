import 'json_readers.dart';

/// A live trip share link (7.4): `{url, expiresAt}`. The token travels after
/// `#` in [url], so it is never sent to a server in a request path or query.
class TripShareLink {
  const TripShareLink({required this.rideId, required this.url, this.expiresAt});

  final String rideId;
  final String url;
  final DateTime? expiresAt;

  factory TripShareLink.fromJson(String rideId, Map<String, dynamic> json) {
    final expires = readString(json['expiresAt']);
    return TripShareLink(
      rideId: rideId,
      url: readString(json['url']) ?? '',
      expiresAt: expires == null ? null : DateTime.tryParse(expires),
    );
  }
}
