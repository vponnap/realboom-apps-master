/**
 * Constants of the HTML report template editor, preview and save flow. Codes (paper sizes, orientations, warning and
 * error codes, placeholder types) are backend values and never translated: each maps to a translation key here, and a
 * code without a key is shown as is (or the server's message is shown).
 */

/** Paper sizes and orientations the HTML renderer accepts, used until (or without) the starter response. */
export const HTML_PAPER_SIZES: readonly string[] = ['A3', 'A4', 'A5', 'LETTER', 'LEGAL'];
export const HTML_ORIENTATIONS: readonly string[] = ['PORTRAIT', 'LANDSCAPE'];
export const HTML_DEFAULT_PAPER_SIZE = 'A4';
export const HTML_DEFAULT_ORIENTATION = 'PORTRAIT';

/** The only report format an HTML template renders. */
export const HTML_TEMPLATE_REPORT_FORMAT = 'PDF';

/** Wait after the last edit before the automatic preview runs. */
export const HTML_PREVIEW_DEBOUNCE_MS = 1500;

/** What the Tab key inserts in the code editor. */
export const HTML_EDITOR_INDENT = '  ';

/** Keys the code editor reacts to (Escape arms "Tab leaves the editor" for keyboard users). */
export const HTML_EDITOR_KEYS = { tab: 'Tab', escape: 'Escape' } as const;

/** Share of the size limit from which the size counter turns to a warning colour. */
export const HTML_SIZE_WARNING_RATIO = 0.9;

/** Bytes per kilobyte of the size counter. */
export const BYTES_PER_KB = 1024;

/** Characters of the SHA-256 shown before the full value (the full one is in the title). */
export const HTML_HASH_PREVIEW_LENGTH = 12;

/** MIME type of the rendered preview. */
export const HTML_PDF_CONTENT_TYPE = 'application/pdf';

/** Name of the downloaded preview when the server sends none. */
export const HTML_PREVIEW_DEFAULT_FILE_NAME = 'html-template-preview.pdf';

/** Target of "Open in new tab". */
export const HTML_PREVIEW_OPEN_TARGET = '_blank';

/** Mustache delimiters, used to show and insert placeholders (code, never translated). */
export const MUSTACHE = { open: '{{', close: '}}', section: '#', end: '/', current: '.' } as const;

/** Placeholder types (from the starter response) whose snippet is a section rather than a value. */
export const HTML_SECTION_TYPES: readonly string[] = ['list', 'flag'];

/** `availableIn` of a placeholder usable anywhere in the template. */
export const HTML_AVAILABLE_ANYWHERE = 'report';

/** Example placeholders shown inside translated hints (passed as params so the braces are never interpolated). */
export const HTML_HINT_EXAMPLES = {
  placeholder: '{{reportName}}',
  generatedAt: '{{generatedAt}}',
} as const;

/** Error code of the answer that carries field errors and removed constructs. */
export const HTML_ERROR_INVALID = 'HTML_TEMPLATE_INVALID';
export const HTML_ERROR_LIMIT = 'HTML_TEMPLATE_LIMIT';

/** Field of `details.fieldErrors` that concerns the template body. */
export const HTML_FIELD_BODY = 'htmlBody';
export const HTML_FIELD_PAPER_SIZE = 'paperSize';
export const HTML_FIELD_ORIENTATION = 'orientation';

/** Fields shown next to their own control; any other field error is listed with the checks. */
export const HTML_INLINE_FIELDS: readonly string[] = [HTML_FIELD_BODY, HTML_FIELD_PAPER_SIZE, HTML_FIELD_ORIENTATION];

const ERR = 'reports.templates.html.errors.';

/** Error code of an answer -> translation key of what the screen says. */
export const HTML_TEMPLATE_ERROR_KEYS: Readonly<Record<string, string>> = {
  HTML_TEMPLATE_INVALID: ERR + 'invalid',
  HTML_TEMPLATE_LIMIT: ERR + 'limitGeneric',
  HTML_TEMPLATE_RENDER_BUSY: ERR + 'busy',
  HTML_TEMPLATE_RENDER_FAILED: ERR + 'renderFailed',
  TEMPLATE_KIND_MISMATCH: ERR + 'kindMismatch',
  CONFLICT: ERR + 'duplicate',
  DATABASE_CONFLICT: ERR + 'duplicate',
  NOT_FOUND: ERR + 'notFound',
  ALREADY_DELETED: ERR + 'notFound',
  VALIDATION_ERROR: ERR + 'invalidRequest',
  INVALID_DATA: ERR + 'invalidRequest',
  BAD_REQUEST: ERR + 'invalidRequest',
};

/** `details.limit` of a 422 HTML_TEMPLATE_LIMIT -> translation key (each takes `{{allowed}}`). */
export const HTML_TEMPLATE_LIMIT_KEYS: Readonly<Record<string, string>> = {
  PAGES: ERR + 'limitPages',
  RENDER_TIME: ERR + 'limitRenderTime',
  ROWS: ERR + 'limitRows',
};

/** HTTP status -> translation key, used when the answer has no known code. */
export const HTML_TEMPLATE_STATUS_KEYS: Readonly<Record<number, string>> = {
  0: ERR + 'network',
  403: ERR + 'forbidden',
  404: ERR + 'notFound',
  409: ERR + 'duplicate',
  422: ERR + 'limitGeneric',
  503: ERR + 'busy',
};

/** Key used when neither the code nor the status is known (the server's message is shown with it). */
export const HTML_TEMPLATE_ERROR_FALLBACK_KEY = ERR + 'generic';

const WARN = 'reports.templates.html.warnings.codes.';

/** Warning code (preview warnings and `details.removed`) -> translation key of its label. */
export const HTML_WARNING_CODE_KEYS: Readonly<Record<string, string>> = {
  REMOVED_ELEMENT: WARN + 'removedElement',
  UNWRAPPED_ELEMENT: WARN + 'unwrappedElement',
  REMOVED_ATTRIBUTE: WARN + 'removedAttribute',
  REMOVED_URL: WARN + 'removedUrl',
  REMOVED_DATA_URI: WARN + 'removedDataUri',
  REMOVED_CSS_IMPORT: WARN + 'removedCssImport',
  REMOVED_FONT_FACE: WARN + 'removedFontFace',
  REMOVED_CSS_URL: WARN + 'removedCssUrl',
  REMOVED_CSS_EXPRESSION: WARN + 'removedCssExpression',
  REMOVED_OBFUSCATED_CSS: WARN + 'removedObfuscatedCss',
  HTML_PARSE_ISSUE: WARN + 'htmlParseIssue',
  UNKNOWN_PLACEHOLDER: WARN + 'unknownPlaceholder',
  UNKNOWN_FIELD: WARN + 'unknownField',
  UNESCAPED_PLACEHOLDER: WARN + 'unescapedPlaceholder',
};

/** Warning code of an unknown placeholder (listed by name above the checks). */
export const HTML_WARNING_UNKNOWN_PLACEHOLDER = 'UNKNOWN_PLACEHOLDER';

/** Field of a field error -> translation key of its label. */
export const HTML_FIELD_LABEL_KEYS: Readonly<Record<string, string>> = {
  htmlBody: 'reports.templates.html.fields.htmlBody',
  paperSize: 'reports.templates.html.fields.paperSize',
  orientation: 'reports.templates.html.fields.orientation',
  reportFormat: 'reports.templates.html.fields.reportFormat',
  templateKind: 'reports.templates.html.fields.templateKind',
  'sampleData.rows': 'reports.templates.html.fields.sampleRows',
};

/** Placeholder type code -> translation key of its label. */
export const HTML_VARIABLE_TYPE_KEYS: Readonly<Record<string, string>> = {
  text: 'reports.templates.html.placeholders.types.text',
  number: 'reports.templates.html.placeholders.types.number',
  flag: 'reports.templates.html.placeholders.types.flag',
  list: 'reports.templates.html.placeholders.types.list',
  map: 'reports.templates.html.placeholders.types.map',
};

/** Orientation code -> translation key of its label. */
export const HTML_ORIENTATION_KEYS: Readonly<Record<string, string>> = {
  PORTRAIT: 'reports.templates.html.orientations.portrait',
  LANDSCAPE: 'reports.templates.html.orientations.landscape',
};

/** Template kind code -> translation key of its short label (list column, view dialog). */
export const TEMPLATE_KIND_LABEL_KEYS: Readonly<Record<string, string>> = {
  STYLE: 'reports.templates.kind.shortStyle',
  HTML: 'reports.templates.kind.shortHtml',
};

/** Translation keys of the save blocker line, the dialogs and the toasts of the HTML flow. */
export const HTML_TEMPLATE_TEXT_KEYS = {
  fixOne: 'reports.templates.html.save.fixOne',
  fixMany: 'reports.templates.html.save.fixMany',
  emptyBody: 'reports.templates.html.save.emptyBody',
  tooLarge: 'reports.templates.html.editor.tooLarge',
  starterTitle: 'reports.templates.html.starterConfirm.title',
  starterMessage: 'reports.templates.html.starterConfirm.message',
  starterConfirm: 'reports.templates.html.starterConfirm.confirm',
  starterCancel: 'reports.templates.html.starterConfirm.cancel',
  unsavedTitle: 'reports.templates.html.unsaved.title',
  unsavedMessage: 'reports.templates.html.unsaved.message',
  unsavedLeave: 'reports.templates.html.unsaved.leave',
  unsavedStay: 'reports.templates.html.unsaved.stay',
  copied: 'reports.templates.html.placeholders.copied',
  copyFailed: 'reports.templates.html.placeholders.copyFailed',
  saved: 'reports.templates.html.toasts.saved',
} as const;

/** A code -> translation key map as templates read it: a code may have no key (then the code itself is shown). */
export type HtmlCodeKeyMap = Readonly<Record<string, string | undefined>>;
