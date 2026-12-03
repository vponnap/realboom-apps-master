import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;

/// Shared look for every PDF this app generates (receipts, data exports).
///
/// The app's palette lives in an `AppPalette` `ThemeExtension` that only
/// exists inside a widget tree, and the brand mark is a `CustomPainter` with
/// no image asset behind it — neither can be reached from a `pw.Widget`. So
/// the print side restates both here, in one place, rather than each document
/// carrying its own copy of the colours.
class PdfBrand {
  const PdfBrand._();

  static const kumkum = PdfColor.fromInt(0xFFA31621);
  static const pasupu = PdfColor.fromInt(0xFFE8A33D);
  static const ink = PdfColor.fromInt(0xFF2B2118);
  static const muted = PdfColor.fromInt(0xFF7A6E63);
  static const hairline = PdfColor.fromInt(0xFFE4DACE);
  static const ivory = PdfColor.fromInt(0xFFFFFBF3);

  static const appName = 'Pasupu Kumkuma Matrimony';

  /// The two overlapping turmeric/kumkum discs of the app's logo, redrawn as
  /// print widgets, next to the app name.
  static pw.Widget wordmark() {
    return pw.Row(
      children: [
        pw.Container(
          width: 18,
          height: 18,
          decoration: const pw.BoxDecoration(
            color: pasupu,
            shape: pw.BoxShape.circle,
          ),
        ),
        pw.Container(
          width: 18,
          height: 18,
          margin: const pw.EdgeInsets.only(left: -6),
          decoration: const pw.BoxDecoration(
            color: kumkum,
            shape: pw.BoxShape.circle,
          ),
        ),
        pw.SizedBox(width: 10),
        pw.Text(
          appName,
          style: pw.TextStyle(
            fontSize: 15,
            fontWeight: pw.FontWeight.bold,
            color: ink,
          ),
        ),
      ],
    );
  }

  /// Wordmark on the left, document kind (plus an optional status line) on the
  /// right — the masthead every generated document opens with.
  static pw.Widget header(String documentKind, {String? subtitle}) {
    return pw.Row(
      mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
      crossAxisAlignment: pw.CrossAxisAlignment.start,
      children: [
        wordmark(),
        pw.Column(
          crossAxisAlignment: pw.CrossAxisAlignment.end,
          children: [
            pw.Text(
              documentKind.toUpperCase(),
              style: pw.TextStyle(
                fontSize: 11,
                letterSpacing: 1.4,
                fontWeight: pw.FontWeight.bold,
                color: kumkum,
              ),
            ),
            if (subtitle != null) ...[
              pw.SizedBox(height: 4),
              pw.Text(
                subtitle,
                style: const pw.TextStyle(fontSize: 10, color: muted),
              ),
            ],
          ],
        ),
      ],
    );
  }

  /// One `label: value` line, the shape both documents use for detail rows.
  static pw.Widget detailRow(
    String label,
    String value, {
    double labelWidth = 130,
  }) {
    return pw.Padding(
      padding: const pw.EdgeInsets.symmetric(vertical: 3),
      child: pw.Row(
        crossAxisAlignment: pw.CrossAxisAlignment.start,
        children: [
          pw.SizedBox(
            width: labelWidth,
            child: pw.Text(
              label,
              style: const pw.TextStyle(fontSize: 10, color: muted),
            ),
          ),
          pw.Expanded(
            child: pw.Text(
              value,
              style: const pw.TextStyle(fontSize: 10, color: ink),
            ),
          ),
        ],
      ),
    );
  }
}
