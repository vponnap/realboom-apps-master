import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:permission_handler/permission_handler.dart';

/// True when the driver has already given a location permission that tracking can use ("Allow all the time" or plain
/// location; on the web, the browser's location). Used to go online straight away instead of opening the setup screen.
Future<bool> hasTrackingLocationPermission() async {
  try {
    return await _locationAllowed().timeout(_permissionCheckTimeout, onTimeout: () => false);
  } catch (_) {
    // The permission plugin is not available on this platform; the caller then shows the setup screen.
    return false;
  }
}

/// A check that does not finish (some browsers never answer the permission query) counts as "not allowed", so tapping Online
/// always does something: it opens the setup screen instead of doing nothing.
const _permissionCheckTimeout = Duration(seconds: 2);

Future<bool> _locationAllowed() async {
  if (kIsWeb) return (await Permission.location.status).isGranted;
  final always = await Permission.locationAlways.status;
  final basic = await Permission.location.status;
  return always.isGranted || basic.isGranted;
}

/// Asks for background location when a driver goes online. Location is the only permission going online needs.
/// "Display over other apps" (the status bubble) and "Ignore battery optimisation" are optional: they are offered on the
/// setup screen (Enable Location Tracking) for a driver who wants them, and are never requested here or required to go
/// online. Tracking still works without them, just without the bubble or with more OS throttling.
///
/// Returns true if location permission (at minimum) is granted.
Future<bool> ensureBackgroundTrackingPermissions(Ref ref) async {
  // "While using the app" first (Android shows the "all the time" question only after it); that is enough to go online.
  final basic = await Permission.location.request();
  if (!basic.isGranted) return false;
  // Foreground-only location is still better than nothing, but the foreground service will get throttled/killed
  // sooner without "Allow all the time"; ask for it, and carry on whatever the answer is.
  if (!kIsWeb) await Permission.locationAlways.request();
  return true;
}
