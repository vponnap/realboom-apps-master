# Rider_ReportService: migration notes

## Licence flags (third-party libraries that need attention)

| Library | Version | Licence | Note |
|---|---|---|---|
| iText (`com.itextpdf:itextpdf`) | 5.5.13.3 | **AGPL-3.0** | Code-built PDFs (STYLE templates). AGPL obligations apply to the deployed service unless a commercial licence is bought; replacing it is an open follow-up. |
| OpenHTMLtoPDF (`io.github.openhtmltopdf:openhtmltopdf-pdfbox`, `-rtl-support`, `-slf4j`) | 1.1.37 | **LGPL-2.1** (core and pdfbox modules) | HTML report templates (template kind HTML). Used unmodified as a separate library jar, which LGPL allows in a proprietary service; if the library itself is ever modified, the modified source must be published. |
| Apache PDFBox (`org.apache.pdfbox:pdfbox`) | 3.0.5 | Apache-2.0 | Used by OpenHTMLtoPDF; pinned above the version it declares. |
| ICU4J (`com.ibm.icu:icu4j`) | 74.2 | Unicode/ICU licence (permissive) | Bidi and Arabic shaping for HTML templates; pinned above the 59.1 OpenHTMLtoPDF declares. |
| JMustache (`com.samskivert:jmustache`) | 1.16 | BSD-3-Clause | Logic-less placeholder filling for HTML templates. |
| jsoup (`org.jsoup:jsoup`) | 1.21.1 | MIT | HTML parsing and sanitising for HTML templates. |
| Noto Sans fonts (`src/main/resources/fonts/noto/`) | notofonts.github.io, unhinted TTF | SIL Open Font License 1.1 (`OFL.txt` alongside) | Embedded (subset) into HTML-template PDFs: Latin (regular, bold), Devanagari, Telugu, Tamil, Kannada, Malayalam, Arabic. |

## HTML report templates (template kind HTML)

See `docs/architecture/html-report-templates.md`. Rollout: deploy with Flyway V2 (`template_kind` column, default
`STYLE`); Mongo needs no migration (a missing `templateKind` reads as STYLE). New privileges 984-988 are granted to
SUPER_ADMIN only.
