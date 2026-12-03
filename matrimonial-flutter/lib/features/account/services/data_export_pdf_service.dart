import 'dart:typed_data';

import 'package:intl/intl.dart';
import '../../../core/timezone/app_date_time.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:printing/printing.dart';

import '../../../core/pdf/pdf_brand.dart';

/// Renders `GET /api/account/export` as a readable document.
///
/// The renderer walks the payload generically rather than naming each section
/// in code. That is deliberate: the export is assembled server-side by
/// composing every feature's own data, so it gains a section whenever a
/// feature does. A hand-written layout per section would silently omit
/// anything added later — the one failure mode a data export must not have,
/// since a customer is entitled to everything held about them.
class DataExportPdfService {
  const DataExportPdfService();

  /// Sections are printed in this order when present; anything else follows
  /// alphabetically, so a newly added section still appears without a change
  /// here — just further down.
  static const _preferredOrder = [
    'account',
    'profile',
    'preference',
    'notificationPreference',
    'interestsSent',
    'interestsReceived',
    'mutualMatches',
    'conversations',
    'favorites',
    'profileViewers',
    'referrals',
    'blockedProfiles',
    'reportsFiled',
    'successStories',
    'deviceTokens',
  ];

  /// Handled in the masthead instead of as a section of its own.
  static const _headerKeys = {'exportedAt'};

  Future<void> shareExport(Map<String, dynamic> export) async {
    final bytes = await buildExport(export);
    final stamp = DateFormat('yyyy-MM-dd').format(DateTime.now());
    await Printing.sharePdf(bytes: bytes, filename: 'my-data-$stamp.pdf');
  }

  /// Separate from [shareExport] so the document can be built and asserted on
  /// without a platform share sheet in the way.
  Future<Uint8List> buildExport(Map<String, dynamic> export) async {
    final document = pw.Document(title: 'My data export');
    final exportedAt = _formatValue(export['exportedAt']);

    document.addPage(
      pw.MultiPage(
        pageFormat: PdfPageFormat.a4,
        margin: const pw.EdgeInsets.all(36),
        header: (context) => context.pageNumber == 1
            ? pw.SizedBox.shrink()
            : pw.Padding(
                padding: const pw.EdgeInsets.only(bottom: 16),
                child: PdfBrand.wordmark(),
              ),
        footer: (context) => pw.Align(
          alignment: pw.Alignment.centerRight,
          child: pw.Text(
            'Page ${context.pageNumber} of ${context.pagesCount}',
            style: const pw.TextStyle(fontSize: 9, color: PdfBrand.muted),
          ),
        ),
        build: (context) => [
          PdfBrand.header('My data export', subtitle: 'Generated $exportedAt'),
          pw.SizedBox(height: 20),
          pw.Text(
            'Everything Pasupu Kumkuma Matrimony holds about your account, as '
            'of the date above. Sections with nothing in them are listed as '
            '"None" rather than hidden, so you can see they were checked.',
            style: const pw.TextStyle(fontSize: 10, color: PdfBrand.muted),
          ),
          pw.SizedBox(height: 8),
          for (final key in _orderedKeys(export)) ..._section(key, export[key]),
        ],
      ),
    );

    return document.save();
  }

  List<String> _orderedKeys(Map<String, dynamic> export) {
    final keys = export.keys.where((k) => !_headerKeys.contains(k)).toList();
    final known = _preferredOrder.where(keys.contains);
    final rest = keys.where((k) => !_preferredOrder.contains(k)).toList()
      ..sort();
    return [...known, ...rest];
  }

  List<pw.Widget> _section(String key, Object? value) {
    return [
      pw.SizedBox(height: 18),
      pw.Container(
        width: double.infinity,
        padding: const pw.EdgeInsets.only(bottom: 5),
        decoration: const pw.BoxDecoration(
          border: pw.Border(bottom: pw.BorderSide(color: PdfBrand.hairline)),
        ),
        child: pw.Text(
          _humanize(key).toUpperCase(),
          style: pw.TextStyle(
            fontSize: 10,
            letterSpacing: 1.2,
            fontWeight: pw.FontWeight.bold,
            color: PdfBrand.kumkum,
          ),
        ),
      ),
      pw.SizedBox(height: 8),
      ..._body(value),
    ];
  }

  List<pw.Widget> _body(Object? value) {
    if (_isEmpty(value)) return [_none()];

    if (value is Map) {
      return _fields(Map<String, dynamic>.from(value));
    }

    if (value is List) {
      // A list of records prints as one indexed block each; a list of plain
      // values collapses onto a single line.
      if (value.every((item) => item is! Map && item is! List)) {
        return [
          pw.Text(
            value.map(_formatValue).join(', '),
            style: const pw.TextStyle(fontSize: 10, color: PdfBrand.ink),
          ),
        ];
      }
      return [for (var i = 0; i < value.length; i++) _listEntry(i, value[i])];
    }

    return [
      pw.Text(
        _formatValue(value),
        style: const pw.TextStyle(fontSize: 10, color: PdfBrand.ink),
      ),
    ];
  }

  pw.Widget _listEntry(int index, Object? item) {
    return pw.Container(
      width: double.infinity,
      margin: const pw.EdgeInsets.only(bottom: 8),
      padding: const pw.EdgeInsets.all(10),
      decoration: pw.BoxDecoration(
        color: PdfBrand.ivory,
        border: pw.Border.all(color: PdfBrand.hairline),
        borderRadius: pw.BorderRadius.circular(6),
      ),
      child: pw.Column(
        crossAxisAlignment: pw.CrossAxisAlignment.start,
        children: [
          pw.Text(
            '#${index + 1}',
            style: pw.TextStyle(
              fontSize: 9,
              fontWeight: pw.FontWeight.bold,
              color: PdfBrand.muted,
            ),
          ),
          pw.SizedBox(height: 4),
          if (item is Map)
            ..._fields(Map<String, dynamic>.from(item))
          else
            pw.Text(
              _formatValue(item),
              style: const pw.TextStyle(fontSize: 10, color: PdfBrand.ink),
            ),
        ],
      ),
    );
  }

  /// A record's fields. A nested record (a conversation's messages, say) is
  /// indented under its own label instead of being flattened away.
  List<pw.Widget> _fields(Map<String, dynamic> record, {int depth = 0}) {
    // Deep enough for every shape the export actually produces; the guard is
    // only here so an unexpectedly recursive payload can't loop forever.
    if (depth > 3) return [_none()];

    final rows = <pw.Widget>[];
    for (final entry in record.entries) {
      final value = entry.value;
      final label = _humanize(entry.key);

      if (value is Map && value.isNotEmpty) {
        rows.add(
          _nested(
            label,
            _fields(Map<String, dynamic>.from(value), depth: depth + 1),
          ),
        );
      } else if (value is List &&
          value.isNotEmpty &&
          value.any((item) => item is Map)) {
        rows.add(
          _nested(label, [
            for (var i = 0; i < value.length; i++)
              if (value[i] is Map)
                ..._fields(
                  Map<String, dynamic>.from(value[i] as Map),
                  depth: depth + 1,
                )
              else
                PdfBrand.detailRow('', _formatValue(value[i])),
          ]),
        );
      } else {
        rows.add(PdfBrand.detailRow(label, _formatValue(value)));
      }
    }
    return rows;
  }

  pw.Widget _nested(String label, List<pw.Widget> children) {
    return pw.Padding(
      padding: const pw.EdgeInsets.only(top: 6, bottom: 4),
      child: pw.Column(
        crossAxisAlignment: pw.CrossAxisAlignment.start,
        children: [
          pw.Text(
            label,
            style: pw.TextStyle(
              fontSize: 10,
              fontWeight: pw.FontWeight.bold,
              color: PdfBrand.ink,
            ),
          ),
          pw.Padding(
            padding: const pw.EdgeInsets.only(left: 12, top: 2),
            child: pw.Column(
              crossAxisAlignment: pw.CrossAxisAlignment.start,
              children: children,
            ),
          ),
        ],
      ),
    );
  }

  pw.Widget _none() => pw.Text(
    'None',
    style: const pw.TextStyle(fontSize: 10, color: PdfBrand.muted),
  );

  bool _isEmpty(Object? value) =>
      value == null ||
      (value is Iterable && value.isEmpty) ||
      (value is Map && value.isEmpty) ||
      (value is String && value.trim().isEmpty);

  /// `interestsSent` → `Interests sent`, so section and field labels read as
  /// language rather than as field names.
  String _humanize(String key) {
    final spaced = key
        .replaceAllMapped(RegExp(r'(?<=[a-z0-9])([A-Z])'), (m) => ' ${m[1]}')
        .replaceAll('_', ' ')
        .trim();
    if (spaced.isEmpty) return key;
    return spaced[0].toUpperCase() + spaced.substring(1).toLowerCase();
  }

  /// The bundled Helvetica the pdf package falls back to has no Unicode
  /// support, so anything outside ASCII (an em dash here, originally) silently
  /// renders as nothing at all. Words, not punctuation.
  static const _notSet = 'Not set';

  String _formatValue(Object? value) {
    if (value == null) return _notSet;
    if (value is bool) return value ? 'Yes' : 'No';
    if (value is String) {
      if (value.trim().isEmpty) return _notSet;
      // Timestamps come back as ISO-8601; anything else is left untouched.
      final parsed = DateTime.tryParse(value);
      if (parsed != null && value.contains('T')) {
        return formatInZone(parsed, 'd MMM yyyy, h:mm a');
      }
      return value;
    }
    if (value is Iterable) return value.map(_formatValue).join(', ');
    return value.toString();
  }
}
