import 'dart:typed_data';

import '../../../core/timezone/app_date_time.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:printing/printing.dart';

import '../../../core/pdf/pdf_brand.dart';
import '../../../l10n/generated/app_localizations.dart';
import '../../monetization/domain/monetization.dart';
import '../domain/payment_transaction.dart';
import '../providers/payments_providers.dart';

/// Renders a receipt as a PDF and hands it to the platform's share/print
/// sheet. Built from the server's own transaction record only — nothing here
/// is computed client-side, so a saved invoice can't disagree with what was
/// actually charged.
///
/// Takes the caller's [AppLocalizations] rather than a BuildContext — a PDF
/// has no widget tree of its own, but its labels should still match whatever
/// language the customer has the app in, so the strings come from the same
/// source the screen that triggered this used.
class InvoicePdfService {
  const InvoicePdfService(this.l10n);

  final AppLocalizations l10n;

  /// Opens the share/print sheet for [transaction]'s receipt.
  ///
  /// `grant` is what the payment unlocked, when known — passed in rather
  /// than re-derived so the PDF says exactly what the screen said.
  Future<void> shareInvoice(
    PaymentTransaction transaction, {
    PaymentGrant? grant,
  }) async {
    final bytes = await buildInvoice(transaction, grant: grant);
    await Printing.sharePdf(
      bytes: bytes,
      filename: 'invoice-${transaction.id}.pdf',
    );
  }

  /// Exposed separately from [shareInvoice] so the document can be built and
  /// asserted on without a platform share sheet in the way.
  Future<Uint8List> buildInvoice(
    PaymentTransaction transaction, {
    PaymentGrant? grant,
  }) async {
    final grantSummary = formatGrantSummary(grant, l10n);
    final document = pw.Document(title: 'Invoice ${transaction.id}');
    const datePattern = 'd MMM yyyy, h:mm a';
    final money =
        transaction.amount.codeText;

    document.addPage(
      pw.Page(
        pageFormat: PdfPageFormat.a4,
        margin: const pw.EdgeInsets.all(36),
        build: (context) => pw.Column(
          crossAxisAlignment: pw.CrossAxisAlignment.start,
          children: [
            PdfBrand.header(
              l10n.invoicePaymentReceipt,
              subtitle: transaction.status.label(l10n),
            ),
            pw.SizedBox(height: 28),
            _summaryBlock(transaction, money),
            pw.SizedBox(height: 24),
            _detailTable(transaction, datePattern),
            if (grantSummary != null) ...[
              pw.SizedBox(height: 24),
              pw.Text(
                l10n.invoiceWhatThisUnlocked,
                style: pw.TextStyle(
                  fontSize: 11,
                  color: PdfBrand.muted,
                  fontWeight: pw.FontWeight.bold,
                ),
              ),
              pw.SizedBox(height: 6),
              pw.Text(grantSummary, style: const pw.TextStyle(fontSize: 12)),
            ],
            pw.Spacer(),
            pw.Divider(color: PdfBrand.hairline),
            pw.SizedBox(height: 8),
            pw.Text(
              l10n.invoiceFooterNote,
              style: const pw.TextStyle(fontSize: 9, color: PdfBrand.muted),
            ),
          ],
        ),
      ),
    );

    return document.save();
  }

  pw.Widget _summaryBlock(PaymentTransaction transaction, String money) {
    return pw.Container(
      padding: const pw.EdgeInsets.all(18),
      decoration: pw.BoxDecoration(
        color: PdfBrand.ivory,
        border: pw.Border.all(color: PdfBrand.hairline),
        borderRadius: pw.BorderRadius.circular(10),
      ),
      child: pw.Row(
        mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
        crossAxisAlignment: pw.CrossAxisAlignment.start,
        children: [
          pw.Column(
            crossAxisAlignment: pw.CrossAxisAlignment.start,
            children: [
              pw.Text(
                transaction.type.label(l10n).toUpperCase(),
                style: const pw.TextStyle(fontSize: 9, color: PdfBrand.muted),
              ),
              pw.SizedBox(height: 5),
              pw.Text(
                transaction.displayName(l10n),
                style: pw.TextStyle(
                  fontSize: 16,
                  fontWeight: pw.FontWeight.bold,
                  color: PdfBrand.ink,
                ),
              ),
            ],
          ),
          pw.Text(
            money,
            style: pw.TextStyle(
              fontSize: 18,
              fontWeight: pw.FontWeight.bold,
              color: PdfBrand.kumkum,
            ),
          ),
        ],
      ),
    );
  }

  pw.Widget _detailTable(
    PaymentTransaction transaction,
    String datePattern,
  ) {
    final rows = <(String, String)>[
      (l10n.paymentFieldTransactionId, transaction.id),
      if (transaction.gatewayReference != null)
        (l10n.paymentFieldGatewayReference, transaction.gatewayReference!),
      (l10n.paymentFieldPaidVia, transaction.gatewayType.label(l10n)),
      (l10n.paymentFieldStatus, transaction.status.label(l10n)),
      (l10n.paymentFieldStarted, formatInZone(transaction.createdAt, datePattern)),
      (
        l10n.paymentFieldLastUpdated,
        formatInZone(transaction.updatedAt, datePattern),
      ),
    ];

    return pw.Column(
      children: [
        for (final (label, value) in rows) PdfBrand.detailRow(label, value),
      ],
    );
  }
}
