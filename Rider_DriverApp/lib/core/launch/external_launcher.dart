import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';

/// Opens a link in another app (dialer, mail, WhatsApp, browser). Answers
/// false when nothing could open it, so the caller can tell the user.
typedef ExternalLauncher = Future<bool> Function(Uri uri);

/// Overridable in tests. Android 11+ needs the matching `<queries>` intents in
/// AndroidManifest.xml, otherwise the launch reports false.
final externalLauncherProvider = Provider<ExternalLauncher>((ref) => launchExternally);

Future<bool> launchExternally(Uri uri) async {
  try {
    return await launchUrl(uri, mode: LaunchMode.externalApplication);
  } catch (_) {
    // PlatformException (no handler) is reported the same as "could not open".
    return false;
  }
}
