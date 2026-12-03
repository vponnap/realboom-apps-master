import 'package:file_picker/file_picker.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import 'doc_upload_rules.dart';
import 'picked_document.dart';

/// Chooses a file from the camera, the gallery or the device's files. An
/// interface so the upload field can be tested without platform channels.
abstract class DocumentPicker {
  /// The chosen file, or null when the member backed out.
  Future<PickedDocument?> pick(DocumentSource source, DocUploadRules rules);
}

/// The real picker: `image_picker` for photos, `file_picker` for files.
class DeviceDocumentPicker implements DocumentPicker {
  const DeviceDocumentPicker();

  /// Photos are re-encoded at this quality: a phone photo can be many megabytes, far more than a document needs.
  static const int photoQuality = 85;

  @override
  Future<PickedDocument?> pick(
    DocumentSource source,
    DocUploadRules rules,
  ) async {
    switch (source) {
      case DocumentSource.camera:
      case DocumentSource.gallery:
        final picked = await ImagePicker().pickImage(
          source: source == DocumentSource.camera
              ? ImageSource.camera
              : ImageSource.gallery,
          imageQuality: photoQuality,
        );
        if (picked == null) return null;
        return PickedDocument(
          name: picked.name,
          bytes: await picked.readAsBytes(),
        );
      case DocumentSource.files:
        final file = await FilePicker.pickFile(
          type: FileType.custom,
          allowedExtensions: rules.allowedExtensions,
        );
        if (file == null) return null;
        return PickedDocument(name: file.name, bytes: await file.readAsBytes());
    }
  }
}

final documentPickerProvider = Provider<DocumentPicker>(
  (ref) => const DeviceDocumentPicker(),
);
