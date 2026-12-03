package com.railcab.wallet.adapter.in.web.statement;

import com.railcab.wallet.application.view.ViewFormat;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.railcab.wallet.application.statement.StatementConstants;
import com.railcab.wallet.application.statement.StatementService;
import com.railcab.wallet.application.statement.StatementView;
import com.railcab.wallet.domain.model.StatementCategory;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Renders a statement as a PDF with OpenPDF. Only the standard base-14 fonts are used (Helvetica, WinAnsi encoding), so the
 * file needs no embedded font and every label is English; a character outside Latin-1 (for example an Indic name) is printed
 * as {@code ?}. The lines table repeats its header on every page and every page carries a footer.
 */
final class StatementPdfWriter {

    static final String FOOTER = "Computer-generated statement";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.ENGLISH);
    private static final float[] LINE_WIDTHS = {15f, 33f, 17f, 11f, 11f, 13f};

    private StatementPdfWriter() {
    }

    /**
     * @param data the statement, with the holder name, title and generation time
     * @param out  destination (the caller closes it)
     * @throws IOException when the PDF cannot be written
     */
    static void write(StatementService.ExportData data, OutputStream out) throws IOException {
        StatementView s = data.statement();
        ZoneId zone = ZoneId.of(s.period().timezone());
        Document document = new Document(PageSize.A4, 28, 28, 32, 44);
        try {
            BaseFont base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new FooterEvent(base));
            document.open();
            Font title = new Font(bold, 16);
            Font normal = new Font(base, 9);
            Font strong = new Font(bold, 9);
            Font small = new Font(base, 8);
            Font head = new Font(bold, 8);

            document.add(new Paragraph(safe(data.title()), title));
            document.add(new Paragraph("Account statement " + s.period().month(), new Font(bold, 12)));
            String holder = data.holderName() == null || data.holderName().isBlank() ? s.account().ownerId() : data.holderName();
            document.add(new Paragraph("Account holder: " + safe(holder), normal));
            document.add(new Paragraph("Account: " + safe(s.account().accountType()) + " "
                    + safe(s.account().accountNo() == null ? "(none yet)" : s.account().accountNo())
                    + (s.account().appCode() == null ? "" : ", app " + safe(s.account().appCode())), normal));
            document.add(new Paragraph("Period: " + stamp(s.period().from(), zone) + " to " + stamp(s.period().to(), zone)
                    + " (" + s.period().timezone() + ", end exclusive)", normal));
            document.add(new Paragraph("Generated: " + STAMP.format(data.generatedAt().atZone(zone)) + " " + s.period().timezone(),
                    normal));
            document.add(new Paragraph(" ", small));

            PdfPTable summary = new PdfPTable(new float[]{50f, 50f});
            summary.setWidthPercentage(60);
            summary.setHorizontalAlignment(Element.ALIGN_LEFT);
            pair(summary, "Opening balance", ViewFormat.text(s.openingBalance()), strong, normal);
            pair(summary, "Total credits", ViewFormat.text(s.totals().credits()), strong, normal);
            pair(summary, "Total debits", ViewFormat.text(s.totals().debits()), strong, normal);
            pair(summary, "Closing balance", ViewFormat.text(s.closingBalance()), strong, normal);
            pair(summary, "Number of lines", Long.toString(s.totals().count()), strong, normal);
            pair(summary, "Reconciled", s.reconciled() ? "Yes" : "NO - contact support", strong, normal);
            document.add(summary);
            document.add(new Paragraph(" ", small));

            PdfPTable lines = new PdfPTable(LINE_WIDTHS);
            lines.setWidthPercentage(100);
            lines.setHeaderRows(1);
            for (String h : new String[]{"Date", "Description", "Reference", "Credit", "Debit", "Balance"}) {
                PdfPCell cell = new PdfPCell(new Phrase(h, head));
                cell.setBackgroundColor(new java.awt.Color(0xE8, 0xE8, 0xE8));
                cell.setHorizontalAlignment(h.equals("Credit") || h.equals("Debit") || h.equals("Balance")
                        ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                lines.addCell(cell);
            }
            lines.addCell(cell(stamp(s.period().from(), zone), small, Element.ALIGN_LEFT));
            lines.addCell(cell("Opening balance", small, Element.ALIGN_LEFT));
            lines.addCell(cell("", small, Element.ALIGN_LEFT));
            lines.addCell(cell("", small, Element.ALIGN_RIGHT));
            lines.addCell(cell("", small, Element.ALIGN_RIGHT));
            lines.addCell(cell(ViewFormat.text(s.openingBalance()), small, Element.ALIGN_RIGHT));
            for (StatementView.Line line : s.lines()) {
                lines.addCell(cell(stamp(line.postedAt(), zone), small, Element.ALIGN_LEFT));
                lines.addCell(cell(line.description(), small, Element.ALIGN_LEFT));
                lines.addCell(cell(reference(line), small, Element.ALIGN_LEFT));
                lines.addCell(cell(ViewFormat.text(line.credit()), small, Element.ALIGN_RIGHT));
                lines.addCell(cell(ViewFormat.text(line.debit()), small, Element.ALIGN_RIGHT));
                lines.addCell(cell(ViewFormat.text(line.balanceAfter()), small, Element.ALIGN_RIGHT));
            }
            lines.addCell(cell(stamp(s.period().to(), zone), small, Element.ALIGN_LEFT));
            lines.addCell(cell("Closing balance", small, Element.ALIGN_LEFT));
            lines.addCell(cell("", small, Element.ALIGN_LEFT));
            lines.addCell(cell(ViewFormat.text(s.totals().credits()), small, Element.ALIGN_RIGHT));
            lines.addCell(cell(ViewFormat.text(s.totals().debits()), small, Element.ALIGN_RIGHT));
            lines.addCell(cell(ViewFormat.text(s.closingBalance()), small, Element.ALIGN_RIGHT));
            document.add(lines);

            document.add(new Paragraph(" ", small));
            document.add(new Paragraph("Summary by category", strong));
            PdfPTable categories = new PdfPTable(new float[]{40f, 20f, 20f, 20f});
            categories.setWidthPercentage(70);
            categories.setHorizontalAlignment(Element.ALIGN_LEFT);
            categories.setHeaderRows(1);
            for (String h : new String[]{"Category", "Credits", "Debits", "Lines"}) {
                PdfPCell cell = new PdfPCell(new Phrase(h, head));
                cell.setBackgroundColor(new java.awt.Color(0xE8, 0xE8, 0xE8));
                categories.addCell(cell);
            }
            for (StatementView.CategoryRow row : s.categories()) {
                categories.addCell(cell(label(row.category()), small, Element.ALIGN_LEFT));
                categories.addCell(cell(ViewFormat.text(row.credits()), small, Element.ALIGN_RIGHT));
                categories.addCell(cell(ViewFormat.text(row.debits()), small, Element.ALIGN_RIGHT));
                categories.addCell(cell(Long.toString(row.count()), small, Element.ALIGN_RIGHT));
            }
            document.add(categories);
            document.close();
        } catch (DocumentException e) {
            throw new IOException("The statement PDF could not be written", e);
        }
    }

    private static void pair(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell l = new PdfPCell(new Phrase(label, labelFont));
        l.setBorder(Rectangle.NO_BORDER);
        PdfPCell v = new PdfPCell(new Phrase(safe(value), valueFont));
        v.setBorder(Rectangle.NO_BORDER);
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(l);
        table.addCell(v);
    }

    private static PdfPCell cell(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(safe(text), font));
        cell.setHorizontalAlignment(align);
        return cell;
    }

    private static String reference(StatementView.Line line) {
        StatementView.Reference ref = line.reference();
        if (ref.referenceId() != null) {
            return (ref.referenceType() == null ? "" : ref.referenceType() + " ") + ref.referenceId();
        }
        return "J " + ref.journalId().substring(0, 8);
    }

    private static String label(String category) {
        try {
            return StatementConstants.CATEGORY_LABELS.getOrDefault(StatementCategory.valueOf(category), category);
        } catch (IllegalArgumentException e) {
            return category;
        }
    }

    private static String stamp(String instant, ZoneId zone) {
        return instant == null ? "" : STAMP.format(Instant.parse(instant).atZone(zone));
    }

    /** Keeps what the base-14 WinAnsi fonts can print; anything else becomes a question mark (never silently dropped). */
    static String safe(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        text.codePoints().forEach(cp -> sb.append(cp >= 32 && cp <= 255 && cp != 127 ? (char) cp : (cp == '\n' ? ' ' : '?')));
        return sb.toString();
    }

    /** Page footer: the fixed statement note and the page number. */
    private static final class FooterEvent extends PdfPageEventHelper {
        private final BaseFont font;

        FooterEvent(BaseFont font) {
            this.font = font;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float y = document.bottom() - 18;
            cb.beginText();
            cb.setFontAndSize(font, 8);
            cb.showTextAligned(Element.ALIGN_LEFT, FOOTER, document.left(), y, 0);
            cb.showTextAligned(Element.ALIGN_RIGHT, "Page " + writer.getPageNumber(), document.right(), y, 0);
            cb.endText();
        }
    }
}
