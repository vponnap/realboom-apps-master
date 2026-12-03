import 'picked_document.dart';

/// Why a chosen file was turned away.
enum DocumentRejection { empty, tooLarge, unsupportedType }

/// Where a file may come from.
enum DocumentSource { camera, gallery, files }

/// Largest file the document service stores (megabytes); the same cap the
/// customer web app's upload uses.
const int kDocumentMaxSizeMb = 10;

/// What a [DocUploadField] accepts. Checked on the device, before any upload, so
/// a refusal never costs a round trip.
class DocUploadRules {
  const DocUploadRules({
    this.allowedKinds = const {
      DocumentKind.image,
      DocumentKind.pdf,
      DocumentKind.word,
    },
    this.maxSizeMb = kDocumentMaxSizeMb,
  });

  /// Photos and PDF / Word documents, up to [kDocumentMaxSizeMb] MB.
  static const DocUploadRules standard = DocUploadRules();

  /// Photos only (a selfie, a profile photo).
  static const DocUploadRules imagesOnly = DocUploadRules(
    allowedKinds: {DocumentKind.image},
  );

  final Set<DocumentKind> allowedKinds;
  final int maxSizeMb;

  int get maxBytes => maxSizeMb * 1024 * 1024;

  bool get allowsImages => allowedKinds.contains(DocumentKind.image);

  /// Extensions the file chooser is limited to.
  List<String> get allowedExtensions => [
    if (allowedKinds.contains(DocumentKind.image)) ...[
      'jpg',
      'jpeg',
      'png',
      'webp',
      'heic',
    ],
    if (allowedKinds.contains(DocumentKind.pdf)) 'pdf',
    if (allowedKinds.contains(DocumentKind.word)) ...['doc', 'docx'],
    if (allowedKinds.contains(DocumentKind.spreadsheet)) ...['xls', 'xlsx'],
    if (allowedKinds.contains(DocumentKind.text)) 'txt',
  ];

  /// A short list for hints: "PDF, JPG, PNG, DOC".
  String get typesLabel {
    final labels = <String>[
      if (allowedKinds.contains(DocumentKind.pdf)) 'PDF',
      if (allowedKinds.contains(DocumentKind.image)) ...['JPG', 'PNG'],
      if (allowedKinds.contains(DocumentKind.word)) 'DOC',
      if (allowedKinds.contains(DocumentKind.spreadsheet)) 'XLS',
      if (allowedKinds.contains(DocumentKind.text)) 'TXT',
    ];
    return labels.join(', ');
  }

  /// Null when [document] is acceptable, otherwise the reason it is not.
  DocumentRejection? check(PickedDocument document) {
    if (document.sizeBytes == 0) return DocumentRejection.empty;
    if (!allowedKinds.contains(document.kind)) {
      return DocumentRejection.unsupportedType;
    }
    if (document.sizeBytes > maxBytes) return DocumentRejection.tooLarge;
    return null;
  }
}
