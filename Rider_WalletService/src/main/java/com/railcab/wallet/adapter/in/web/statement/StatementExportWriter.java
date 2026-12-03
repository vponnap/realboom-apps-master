package com.railcab.wallet.adapter.in.web.statement;

import com.railcab.wallet.application.Inputs;
import com.railcab.wallet.application.statement.StatementService;
import com.railcab.wallet.application.statement.StatementView;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Turns an exported statement into the HTTP response of the chosen format (CSV is streamed, PDF is built in memory). */
public final class StatementExportWriter {

    /** Supported export formats. */
    public enum Format {
        CSV("csv", new MediaType("text", "csv", StandardCharsets.UTF_8)),
        PDF("pdf", MediaType.APPLICATION_PDF);

        private final String extension;
        private final MediaType mediaType;

        Format(String extension, MediaType mediaType) {
            this.extension = extension;
            this.mediaType = mediaType;
        }

        /**
         * @param text csv or pdf, any case
         * @return the format; VALIDATION_ERROR for anything else
         */
        public static Format parse(String text) {
            if (text == null || text.isBlank()) {
                return CSV;
            }
            return switch (text.trim().toLowerCase(Locale.ROOT)) {
                case "csv" -> CSV;
                case "pdf" -> PDF;
                default -> throw Inputs.invalid("format must be csv or pdf");
            };
        }
    }

    private StatementExportWriter() {
    }

    /**
     * @param format the chosen format
     * @param data   the statement with all lines
     * @return the download response
     */
    public static ResponseEntity<?> response(Format format, StatementService.ExportData data) {
        StatementView statement = data.statement();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(format.mediaType);
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName(statement, format)).build());
        headers.setCacheControl("no-store");
        if (format == Format.CSV) {
            StreamingResponseBody body = out -> {
                try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
                    StatementCsvWriter.write(statement, writer);
                }
            };
            return ResponseEntity.ok().headers(headers).body(body);
        }
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        try {
            StatementPdfWriter.write(data, pdf);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return ResponseEntity.ok().headers(headers).body(pdf.toByteArray());
    }

    /** @return {@code statement-2026-10-<owner>.csv}, with the owner reduced to letters, digits, dash and underscore */
    static String fileName(StatementView statement, Format format) {
        String owner = statement.account().ownerId() == null ? "account"
                : statement.account().ownerId().replaceAll("[^A-Za-z0-9_-]", "_");
        return "statement-" + statement.period().month() + "-" + owner + "." + format.extension;
    }
}
