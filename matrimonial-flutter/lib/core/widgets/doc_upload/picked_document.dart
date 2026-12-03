import 'dart:typed_data';

/// What kind of file a document is, for the icon shown and for how it is opened.
enum DocumentKind { image, pdf, word, spreadsheet, text, other }

/// Image extensions the component treats as photos (opened in the full-screen
/// preview instead of another app).
const Set<String> kImageExtensions = {
  'jpg',
  'jpeg',
  'png',
  'webp',
  'gif',
  'bmp',
  'heic',
  'heif',
};

const Map<String, String> _mimeByExtension = {
  'jpg': 'image/jpeg',
  'jpeg': 'image/jpeg',
  'png': 'image/png',
  'webp': 'image/webp',
  'gif': 'image/gif',
  'bmp': 'image/bmp',
  'heic': 'image/heic',
  'heif': 'image/heif',
  'pdf': 'application/pdf',
  'doc': 'application/msword',
  'docx':
      'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  'xls': 'application/vnd.ms-excel',
  'xlsx': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  'txt': 'text/plain',
};

/// The extension of [fileName] in lower case, without the dot; empty when there is none.
String extensionOf(String fileName) {
  final dot = fileName.lastIndexOf('.');
  if (dot < 0 || dot == fileName.length - 1) return '';
  return fileName.substring(dot + 1).toLowerCase();
}

/// The media type for a file name, from its extension; `application/octet-stream` when unknown.
String mimeTypeForName(String fileName) =>
    _mimeByExtension[extensionOf(fileName)] ?? 'application/octet-stream';

/// A file the member chose, held in memory (so it works the same on a phone and
/// in the browser, where there is no file path).
class PickedDocument {
  PickedDocument({required this.name, required this.bytes, String? mimeType})
    : mimeType = _clean(mimeType) ?? mimeTypeForName(name);

  final String name;
  final Uint8List bytes;
  final String mimeType;

  int get sizeBytes => bytes.length;

  String get extension => extensionOf(name);

  DocumentKind get kind {
    if (mimeType.startsWith('image/') || kImageExtensions.contains(extension)) {
      return DocumentKind.image;
    }
    if (mimeType == 'application/pdf' || extension == 'pdf') {
      return DocumentKind.pdf;
    }
    if (extension == 'doc' ||
        extension == 'docx' ||
        mimeType.contains('word')) {
      return DocumentKind.word;
    }
    if (extension == 'xls' ||
        extension == 'xlsx' ||
        mimeType.contains('excel') ||
        mimeType.contains('spreadsheet')) {
      return DocumentKind.spreadsheet;
    }
    if (extension == 'txt' || mimeType == 'text/plain') {
      return DocumentKind.text;
    }
    return DocumentKind.other;
  }

  bool get isImage => kind == DocumentKind.image;

  /// The file name made safe to write to disk: path separators and other
  /// characters a file system may refuse become underscores.
  String get safeFileName {
    final cleaned = name
        .replaceAll(RegExp(r'[\\/:*?"<>|\x00-\x1f]'), '_')
        .trim();
    return cleaned.isEmpty ? 'document' : cleaned;
  }

  static String? _clean(String? mime) {
    final value = mime?.trim().toLowerCase();
    return value == null || value.isEmpty ? null : value;
  }
}

/// "850 B", "12.4 KB", "3.2 MB".
String formatDocumentSize(int bytes) {
  if (bytes < 1024) return '$bytes B';
  if (bytes < 1024 * 1024) return '${(bytes / 1024).toStringAsFixed(1)} KB';
  return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
}
