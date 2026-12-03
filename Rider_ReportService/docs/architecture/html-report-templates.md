# HTML report templates

A report template is either **STYLE** (the original kind: styles for the code-built PDF/Excel) or **HTML** (an
administrator writes the page in HTML + CSS with Mustache placeholders; the service fills, sanitises and renders it to
PDF). HTML templates apply to **PDF output only**. Code: `com.railcab.reports.htmltemplate`.

## Flow

save: size, page setup, PDF-only, placeholder syntax, sanitiser dry-run (anything removed -> 400 with the list) -> store
the body exactly as written with SHA-256, size and warnings -> audit (hash + size, never the body).

render (preview and report runs): build data model -> fill (JMustache, HTML-escaped, reflection-free, no partials) ->
sanitise the filled HTML (so data can never inject markup) -> OpenHTMLtoPDF with bundled fonts, every external/file
resource refused, page cap checked after layout -> PDF. Runs in a bounded executor with a time limit.

A report configuration picks an HTML template for its PDF with `ReportSpec.htmlTemplateCode`; `templateCode` stays the
style template (also used by Excel/CSV). `PdfReportFormatWriterStrategy` branches: HTML template -> HTML renderer;
otherwise `PdfGenerator.writePdf` exactly as before.

## Data model (placeholders)

Single source of truth: `HtmlTemplateVariables` (also returned by `GET /api/v1/reports/template-config/html/starter`).

Report level: `reportName`, `reportCode`, `applicationName`, `productName`, `templateName`, `generatedAt`
(dd-MM-yyyy HH:mm), `generatedDate` (dd-MM-yyyy), `timeZone`, `frequency`, `fromDate`, `toDate`, `parameters` (list:
`name`, `operator`, `value`), `hasParameters`, `columns` (list: `key`, `label`, `number`), `columnCount`, `rows` (list:
`number`, `odd`, `even`, `cells` (list of text, print with `{{.}}`), `fields` (map by column key / custom field name)),
`rowCount`, `hasRows`, `totalCount`, `totalAmount`, `hasTotalAmount`, `customFields` (list: `name`, `label`, `dataType`),
`hasCustomFields`. JMustache built-ins `-first`, `-last`, `-index` work inside sections.

Time zone of `generatedAt`: template `renderTimeZone`, else report `businessTimeZone`, else `scheduleTimeZone`, else
`railcab.reports.html-template.default-time-zone`.

Placeholders inside `<style>` are not supported (HTML escaping does not apply to CSS). Unknown placeholders render empty
and are reported as warnings by save and preview.

Starter template: `src/main/resources/templates/html/starter-report.html`.

## Sanitiser

Removed with content: script, noscript, iframe, frame(set), object, embed, applet, param, link, base, form and every
form control, svg, math, audio, video, source, track, canvas, portal, template, dialog, slot, picture, map, area, meta
with http-equiv. Unknown elements are unwrapped (text kept). Attributes: all `on*` handlers, every URL attribute except
`<a href="#...">` and `<img src="data:image/(png|jpeg|gif);base64,...">` within the size cap, any value with a script
scheme. CSS (`<style>` and `style=`): `@import`, `@font-face` removed; `url(...)` other than allowed data images ->
`none`; `expression()`, `image-set()`, `behavior`, `-moz-binding`, `javascript:` neutralised; CSS hiding any of these
behind escape sequences is dropped entirely. The renderer additionally refuses every non-data resource (SSRF/LFI) and
receives a DOM built by jsoup, so no XML parser ever sees the input (XXE-safe).

## Fonts

Noto Sans (OFL 1.1) registered as `Noto Sans`, `Noto Sans Devanagari`, `Noto Sans Telugu`, `Noto Sans Tamil`,
`Noto Sans Kannada`, `Noto Sans Malayalam`, `Noto Sans Arabic`, each also as a fallback. Arabic is shaped and reordered
(ICU). Devanagari gets PDFBox's GSUB shaping (conjuncts, pre-base vowel signs). Telugu, Tamil, Kannada and Malayalam are
**not shaped** by PDFBox 3.0.x: the glyphs are present and the text extracts correctly, but conjuncts and some vowel
signs display as separate glyphs. Needs a visual check by a native reader before relying on those scripts.
