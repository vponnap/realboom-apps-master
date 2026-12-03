import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'document_opener_io.dart'
    if (dart.library.js_interop) 'document_opener_web.dart';
import 'picked_document.dart';

/// What happened when a document was handed to the device to open.
enum OpenOutcome {
  /// Handed to an app (or opened in a new browser tab).
  opened,

  /// No app on the device can open this kind of file.
  noApp,

  /// Anything else: the file could not be written, or the browser blocked the new tab.
  failed,
}

/// Opens a document outside the app: a PDF or Word file in the viewer the device
/// has for it. (Photos are not opened here: the upload field shows them in its
/// own full-screen preview.) An interface so tests need no platform channel.
abstract class DocumentOpener {
  Future<OpenOutcome> open(PickedDocument document);
}

/// The real opener: a temporary file handed to the system on a phone, a new
/// browser tab on the web.
class PlatformDocumentOpener implements DocumentOpener {
  const PlatformDocumentOpener();

  @override
  Future<OpenOutcome> open(PickedDocument document) =>
      openDocumentOnPlatform(document);
}

final documentOpenerProvider = Provider<DocumentOpener>(
  (ref) => const PlatformDocumentOpener(),
);
