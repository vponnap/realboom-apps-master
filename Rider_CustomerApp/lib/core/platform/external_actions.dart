import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:share_plus/share_plus.dart';
import 'package:url_launcher/url_launcher.dart';

/// Opens the system share sheet. A seam over share_plus so screens and
/// controllers can be tested without the platform channel.
class TextSharer {
  const TextSharer();

  Future<void> share(String text, {String? subject}) => Share.share(text, subject: subject);
}

/// Opens a URL (tel:, mailto:, https:, whatsapp) in the app that handles it.
/// Always awaited and never gated on canLaunchUrl (on Android 11+ that needs
/// <queries> entries and still says false on some devices): the launch itself
/// is the check. Returns false when nothing could open it.
class UrlOpener {
  const UrlOpener();

  Future<bool> open(Uri uri) async {
    try {
      return await launchUrl(uri, mode: LaunchMode.externalApplication);
    } catch (_) {
      // PlatformException (no handler, or ACTIVITY_NOT_FOUND) is a failed launch like a false.
      return false;
    }
  }
}

final textSharerProvider = Provider<TextSharer>((ref) => const TextSharer());

final urlOpenerProvider = Provider<UrlOpener>((ref) => const UrlOpener());

/// Opens [uri] through [urlOpenerProvider] and shows [failureMessage] in a
/// snackbar when it cannot be opened. Returns whether it opened.
Future<bool> openExternalOrNotify(
  BuildContext context,
  WidgetRef ref,
  Uri uri, {
  required String failureMessage,
}) async {
  final messenger = ScaffoldMessenger.maybeOf(context);
  final opened = await ref.read(urlOpenerProvider).open(uri);
  if (!opened) {
    messenger?.showSnackBar(SnackBar(content: Text(failureMessage)));
  }
  return opened;
}
