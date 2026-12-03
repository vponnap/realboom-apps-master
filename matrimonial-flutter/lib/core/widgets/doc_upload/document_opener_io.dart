import 'dart:io';

import 'package:open_filex/open_filex.dart';

import 'document_opener.dart';
import 'picked_document.dart';

/// Writes the document to a temporary file and asks the system to open it, which
/// shows the viewer the device has for that kind of file (a PDF reader, a Word
/// app, the gallery).
Future<OpenOutcome> openDocumentOnPlatform(PickedDocument document) async {
  try {
    final folder = await Directory.systemTemp.createTemp('pkm_documents');
    final file = File(
      '${folder.path}${Platform.pathSeparator}${document.safeFileName}',
    );
    await file.writeAsBytes(document.bytes, flush: true);
    final result = await OpenFilex.open(file.path, type: document.mimeType);
    return switch (result.type) {
      ResultType.done => OpenOutcome.opened,
      ResultType.noAppToOpen => OpenOutcome.noApp,
      _ => OpenOutcome.failed,
    };
  } catch (_) {
    return OpenOutcome.failed;
  }
}
