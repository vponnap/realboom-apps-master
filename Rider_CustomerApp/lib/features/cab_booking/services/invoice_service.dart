import 'package:intl/intl.dart';
import '../../../core/timezone/app_date_time.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:printing/printing.dart';

import '../../../core/money/money.dart';
import '../../../core/money/money_constants.dart';
import '../cab_booking_constants.dart';
import '../domain/invoice_models.dart';

class InvoiceService {
  static final _inr = NumberFormat('#,##0.00', 'en_IN');

  /// Currency code and amount with the currency's decimals, e.g.
  /// `INR 1,250.00` (a missing amount prints as zero in the default currency).
  static String _money(Money? amount) {
    final m = amount ?? Money.of(0);
    final digits = NumberFormat.decimalPatternDigits(
      locale: MoneyConstants.displayLocale,
      decimalDigits: Money.decimalsFor(m.code),
    );
    return '${m.code} ${digits.format(m.value)}';
  }

  /// Builds the PDF document and opens the native share/print sheet.
  static Future<void> shareInvoice(RideInvoice invoice) async {
    final doc = pw.Document();
    doc.addPage(pw.Page(
      pageFormat: PdfPageFormat.a4,
      margin: const pw.EdgeInsets.all(32),
      build: (ctx) => _buildPage(ctx, invoice),
    ));
    final safeInvoiceNumber = invoice.invoiceNumber.replaceAll(
      RegExp(r'[^A-Za-z0-9_-]'),
      '_',
    );
    await Printing.sharePdf(
      bytes: await doc.save(),
      filename: 'rider_Receipt_$safeInvoiceNumber.pdf',
    );
  }

  static pw.Widget _buildPage(pw.Context ctx, RideInvoice inv) {
    return pw.Column(
      crossAxisAlignment: pw.CrossAxisAlignment.stretch,
      children: [
        _header(inv),
        pw.SizedBox(height: 20),
        _infoRow(inv),
        pw.SizedBox(height: 16),
        _route(inv),
        pw.SizedBox(height: 16),
        _fareTable(inv),
        pw.SizedBox(height: 16),
        _paymentRow(inv),
        pw.Spacer(),
        _receiptFooter(),
      ],
    );
  }

  // ── Header ─────────────────────────────────────────────────────────────────
  static pw.Widget _header(RideInvoice inv) {
    return pw.Container(
      padding: const pw.EdgeInsets.all(16),
      decoration: pw.BoxDecoration(
        color: const PdfColor.fromInt(0xFF176FA8),
        borderRadius: pw.BorderRadius.circular(8),
      ),
      child: pw.Row(
        mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
        children: [
          pw.Column(
            crossAxisAlignment: pw.CrossAxisAlignment.start,
            children: [
              pw.Text('BEST RIDE',
                  style: pw.TextStyle(
                    color: PdfColors.white,
                    fontSize: 22,
                    fontWeight: pw.FontWeight.bold,
                  )),
              pw.Text('Ride Invoice',
                  style: const pw.TextStyle(
                    color: PdfColor.fromInt(0xFFAEC6E8),
                    fontSize: 12,
                  )),
            ],
          ),
          pw.Column(
            crossAxisAlignment: pw.CrossAxisAlignment.end,
            children: [
              pw.Text(inv.invoiceNumber,
                  style: pw.TextStyle(
                    color: PdfColors.white,
                    fontSize: 13,
                    fontWeight: pw.FontWeight.bold,
                  )),
              if (inv.tripDate != null)
                pw.Text(_formatDate(inv.tripDate!),
                    style: const pw.TextStyle(
                      color: PdfColor.fromInt(0xFFAEC6E8),
                      fontSize: 10,
                    )),
            ],
          ),
        ],
      ),
    );
  }

  // ── Customer + Driver info ─────────────────────────────────────────────────
  static pw.Widget _infoRow(RideInvoice inv) {
    return pw.Row(
      crossAxisAlignment: pw.CrossAxisAlignment.start,
      children: [
        pw.Expanded(child: _infoCard('Customer', [
          inv.customerName ?? 'Valued Customer',
          if (inv.customerPhone != null) inv.customerPhone!,
        ])),
        pw.SizedBox(width: 12),
        pw.Expanded(child: _infoCard('Driver', [
          inv.driverName ?? 'Your Driver',
          if (inv.vehicleNumber != null) inv.vehicleNumber!,
          if (inv.vehicleModel != null) inv.vehicleModel!,
        ])),
      ],
    );
  }

  static pw.Widget _infoCard(String title, List<String> lines) {
    return pw.Container(
      padding: const pw.EdgeInsets.all(12),
      decoration: pw.BoxDecoration(
        border: pw.Border.all(color: const PdfColor.fromInt(0xFFDDE3ED)),
        borderRadius: pw.BorderRadius.circular(6),
      ),
      child: pw.Column(
        crossAxisAlignment: pw.CrossAxisAlignment.start,
        children: [
          pw.Text(title.toUpperCase(),
              style: pw.TextStyle(
                fontSize: 9,
                fontWeight: pw.FontWeight.bold,
                color: const PdfColor.fromInt(0xFF6B7280),
              )),
          pw.SizedBox(height: 4),
          ...lines.map((l) => pw.Text(l,
              style: const pw.TextStyle(fontSize: 11))),
        ],
      ),
    );
  }

  // ── Route ──────────────────────────────────────────────────────────────────
  static pw.Widget _route(RideInvoice inv) {
    return pw.Container(
      padding: const pw.EdgeInsets.all(12),
      decoration: pw.BoxDecoration(
        color: const PdfColor.fromInt(0xFFF8FAFC),
        border: pw.Border.all(color: const PdfColor.fromInt(0xFFDDE3ED)),
        borderRadius: pw.BorderRadius.circular(6),
      ),
      child: pw.Column(
        crossAxisAlignment: pw.CrossAxisAlignment.start,
        children: [
          pw.Text('TRIP ROUTE',
              style: pw.TextStyle(
                fontSize: 9,
                fontWeight: pw.FontWeight.bold,
                color: const PdfColor.fromInt(0xFF6B7280),
              )),
          pw.SizedBox(height: 8),
          _routeStop('Pickup', inv.pickupLocation ?? '—',
              const PdfColor.fromInt(0xFF0A7A42)),
          pw.SizedBox(height: 6),
          _routeStop('Drop', inv.dropLocation ?? '—',
              const PdfColor.fromInt(0xFFDC2626)),
          pw.SizedBox(height: 8),
          pw.Row(children: [
            pw.Text('Distance: ',
                style: pw.TextStyle(
                    fontSize: 10,
                    fontWeight: pw.FontWeight.bold,
                    color: const PdfColor.fromInt(0xFF374151))),
            pw.Text('${inv.distanceKm.toStringAsFixed(1)} km',
                style: const pw.TextStyle(fontSize: 10)),
            if (inv.vehicleType != null) ...[
              pw.SizedBox(width: 16),
              pw.Text('Vehicle: ',
                  style: pw.TextStyle(
                      fontSize: 10,
                      fontWeight: pw.FontWeight.bold,
                      color: const PdfColor.fromInt(0xFF374151))),
              pw.Text(inv.vehicleType!,
                  style: const pw.TextStyle(fontSize: 10)),
            ],
          ]),
        ],
      ),
    );
  }

  static pw.Widget _routeStop(String label, String text, PdfColor color) {
    return pw.Row(
      crossAxisAlignment: pw.CrossAxisAlignment.start,
      children: [
        pw.Container(
          width: 8,
          height: 8,
          margin: const pw.EdgeInsets.only(top: 2, right: 8),
          decoration: pw.BoxDecoration(
            color: color,
            shape: pw.BoxShape.circle,
          ),
        ),
        pw.Expanded(
          child: pw.Column(
            crossAxisAlignment: pw.CrossAxisAlignment.start,
            children: [
              pw.Text(label.toUpperCase(),
                  style: pw.TextStyle(
                      fontSize: 8,
                      fontWeight: pw.FontWeight.bold,
                      color: const PdfColor.fromInt(0xFF6B7280))),
              pw.Text(text, style: const pw.TextStyle(fontSize: 11)),
            ],
          ),
        ),
      ],
    );
  }

  // ── Fare table ─────────────────────────────────────────────────────────────
  static pw.Widget _fareTable(RideInvoice inv) {
    final rows = [
      ('Base Fare', inv.fareAmount),
      if (inv.waitingCharge?.isPositive ?? false) (WaitingStrings.fareLine, inv.waitingCharge),
      if (inv.tipAmount?.isPositive ?? false) ('Tip', inv.tipAmount),
    ];

    return pw.Container(
      decoration: pw.BoxDecoration(
        border: pw.Border.all(color: const PdfColor.fromInt(0xFFDDE3ED)),
        borderRadius: pw.BorderRadius.circular(6),
      ),
      child: pw.Column(
        children: [
          pw.Container(
            padding: const pw.EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: const pw.BoxDecoration(
              color: PdfColor.fromInt(0xFFF8FAFC),
              borderRadius: pw.BorderRadius.only(
                topLeft: pw.Radius.circular(6),
                topRight: pw.Radius.circular(6),
              ),
            ),
            child: pw.Row(
              mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
              children: [
                pw.Text('FARE BREAKDOWN',
                    style: pw.TextStyle(
                        fontSize: 9,
                        fontWeight: pw.FontWeight.bold,
                        color: const PdfColor.fromInt(0xFF6B7280))),
              ],
            ),
          ),
          ...rows.map((r) => _receiptFareRow(r.$1, r.$2)),
          _receiptFareRow(
            'Total paid',
            inv.totalAmount,
            bold: true,
            highlight: true,
          ),
        ],
      ),
    );
  }

  static pw.Widget _receiptFareRow(
    String label,
    Money? amount, {
    bool bold = false,
    bool highlight = false,
  }) {
    return pw.Container(
      color: highlight
          ? const PdfColor.fromInt(0xFFECF5FF)
          : PdfColors.white,
      padding: const pw.EdgeInsets.symmetric(horizontal: 12, vertical: 9),
      child: pw.Row(
        mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
        children: [
          pw.Text(
            label,
            style: pw.TextStyle(
              fontSize: 12,
              fontWeight: bold ? pw.FontWeight.bold : pw.FontWeight.normal,
            ),
          ),
          pw.Text(
            _money(amount),
            style: pw.TextStyle(
              fontSize: 12,
              fontWeight: bold ? pw.FontWeight.bold : pw.FontWeight.normal,
              color: highlight
                  ? const PdfColor.fromInt(0xFF176FA8)
                  : PdfColors.black,
            ),
          ),
        ],
      ),
    );
  }

  static pw.Widget _fareRow(String label, double amount,
      {bool bold = false, bool highlight = false, bool divider = false}) {
    final bg = highlight
        ? const PdfColor.fromInt(0xFFECF5FF)
        : PdfColors.white;
    return pw.Container(
      color: bg,
      padding: const pw.EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      child: pw.Row(
        mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
        children: [
          pw.Text(label,
              style: pw.TextStyle(
                fontSize: 12,
                fontWeight: bold ? pw.FontWeight.bold : pw.FontWeight.normal,
              )),
          pw.Text('₹${_inr.format(amount)}',
              style: pw.TextStyle(
                fontSize: 12,
                fontWeight: bold ? pw.FontWeight.bold : pw.FontWeight.normal,
                color: highlight
                    ? const PdfColor.fromInt(0xFF2897D5)
                    : PdfColors.black,
              )),
        ],
      ),
    );
  }

  // ── Payment row ────────────────────────────────────────────────────────────
  static pw.Widget _paymentRow(RideInvoice inv) {
    final method = inv.paymentMethod ?? 'Cash';
    final status = inv.paymentStatus ?? 'CASH_COLLECTED';
    final statusColor = (status == 'SUCCESS' || status == 'CASH_COLLECTED')
        ? const PdfColor.fromInt(0xFF0A7A42)
        : const PdfColor.fromInt(0xFFB05A00);

    return pw.Container(
      padding: const pw.EdgeInsets.all(12),
      decoration: pw.BoxDecoration(
        border: pw.Border.all(color: const PdfColor.fromInt(0xFFDDE3ED)),
        borderRadius: pw.BorderRadius.circular(6),
      ),
      child: pw.Row(
        mainAxisAlignment: pw.MainAxisAlignment.spaceBetween,
        children: [
          pw.Column(
            crossAxisAlignment: pw.CrossAxisAlignment.start,
            children: [
              pw.Text('PAYMENT',
                  style: pw.TextStyle(
                      fontSize: 9,
                      fontWeight: pw.FontWeight.bold,
                      color: const PdfColor.fromInt(0xFF6B7280))),
              pw.SizedBox(height: 4),
              pw.Text(method, style: const pw.TextStyle(fontSize: 12)),
            ],
          ),
          pw.Container(
            padding:
                const pw.EdgeInsets.symmetric(horizontal: 10, vertical: 4),
            decoration: pw.BoxDecoration(
              color: statusColor,
              borderRadius: pw.BorderRadius.circular(20),
            ),
            child: pw.Text(
              status.replaceAll('_', ' '),
              style: pw.TextStyle(
                color: PdfColors.white,
                fontSize: 10,
                fontWeight: pw.FontWeight.bold,
              ),
            ),
          ),
        ],
      ),
    );
  }

  // ── Footer ─────────────────────────────────────────────────────────────────
  static pw.Widget _footer() {
    return pw.Column(
      children: [
        pw.Divider(color: const PdfColor.fromInt(0xFFDDE3ED)),
        pw.SizedBox(height: 6),
        pw.Center(
          child: pw.Text(
            'Thank you for riding with BEST RIDE  •  support@bestride.in',
            style: const pw.TextStyle(
              fontSize: 9,
              color: PdfColor.fromInt(0xFF6B7280),
            ),
          ),
        ),
      ],
    );
  }

  static pw.Widget _receiptFooter() {
    return pw.Column(
      children: [
        pw.Divider(color: const PdfColor.fromInt(0xFFDDE3ED)),
        pw.SizedBox(height: 6),
        pw.Center(
          child: pw.Text(
            'Thank you for riding with BEST RIDE  |  contact@bestride.in',
            style: const pw.TextStyle(
              fontSize: 9,
              color: PdfColor.fromInt(0xFF6B7280),
            ),
          ),
        ),
      ],
    );
  }

  // ── Helpers ────────────────────────────────────────────────────────────────
  static String _formatDate(String raw) {
    try {
      return formatInZone(raw, 'd MMM yyyy, h:mm a', fallback: raw);
    } catch (_) {
      return raw;
    }
  }
}
