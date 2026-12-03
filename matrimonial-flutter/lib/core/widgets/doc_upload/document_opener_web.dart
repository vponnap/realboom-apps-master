import 'dart:js_interop';

import 'package:web/web.dart' as web;

import 'document_opener.dart';
import 'picked_document.dart';

/// Opens the document in a new browser tab, through a temporary object URL (a
/// browser shows a PDF in its own viewer and offers to download other files).
Future<OpenOutcome> openDocumentOnPlatform(PickedDocument document) async {
  try {
    final blob = web.Blob(
      [document.bytes.toJS].toJS,
      web.BlobPropertyBag(type: document.mimeType),
    );
    final url = web.URL.createObjectURL(blob);
    final tab = web.window.open(url, '_blank');
    // Null when the browser blocked the new tab (it was not opened from a tap).
    return tab == null ? OpenOutcome.failed : OpenOutcome.opened;
  } catch (_) {
    return OpenOutcome.failed;
  }
}
