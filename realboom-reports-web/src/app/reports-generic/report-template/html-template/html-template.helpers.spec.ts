import { HttpErrorResponse } from '@angular/common/http';
import { HtmlPreviewResponse } from '../../../shared/html-template.model';
import {
  base64ToBlob,
  buildHtmlCreateRequest,
  buildHtmlPreviewRequest,
  buildHtmlUpdateRequest,
  collectIssues,
  draftSnapshot,
  fieldErrorsFor,
  formatBytes,
  HtmlTemplateDraft,
  htmlSaveBlocker,
  insertAtCursor,
  isBlank,
  lineCount,
  lineNumberText,
  NO_HTML_TEMPLATE_ISSUES,
  otherFieldErrors,
  parseHtmlTemplateError,
  placeholderLabel,
  placeholderSnippet,
  sectionLabel,
  shortHash,
  unknownPlaceholderNames,
  unsuccessfulAnswerError,
  utf8ByteLength,
} from './html-template.helpers';

const DRAFT: HtmlTemplateDraft = {
  productName: 'PAY', templateName: 'Daily', description: 'Daily html', htmlBody: '<p>{{reportName}}</p>',
  paperSize: 'A4', orientation: 'LANDSCAPE', timeZone: '',
};

function httpError(status: number, responseObject: unknown, message = 'server says'): HttpErrorResponse {
  return new HttpErrorResponse({ status, error: { success: false, message, responseObject } });
}

function preview(partial: Partial<HtmlPreviewResponse>): HtmlPreviewResponse {
  return { contentType: 'application/pdf', fileName: 'p.pdf', pdfBase64: 'JVBE', sizeBytes: 10, pageCount: 1, saveable: true, warnings: [], ...partial };
}

describe('html template helpers', () => {
  describe('editor text', () => {
    it('isBlank treats empty, null and whitespace as blank', () => {
      expect(isBlank('')).toBe(true);
      expect(isBlank(null)).toBe(true);
      expect(isBlank(undefined)).toBe(true);
      expect(isBlank(' \n\t')).toBe(true);
      expect(isBlank(' a ')).toBe(false);
    });

    it('counts lines (an empty text has one) and numbers the gutter', () => {
      expect(lineCount('')).toBe(1);
      expect(lineCount(null)).toBe(1);
      expect(lineCount('a')).toBe(1);
      expect(lineCount('a\nb\n')).toBe(3);
      expect(lineNumberText('a\nb\nc')).toBe('1\n2\n3');
      expect(lineNumberText(undefined)).toBe('1');
    });

    it('inserts at the cursor, replaces a selection and puts the caret after the insert', () => {
      expect(insertAtCursor('abcd', 2, 2, 'XY')).toEqual({ value: 'abXYcd', caret: 4 });
      expect(insertAtCursor('abcd', 1, 3, '-')).toEqual({ value: 'a-d', caret: 2 });
    });

    it('clamps out-of-range positions and appends when there is no cursor', () => {
      expect(insertAtCursor('ab', -5, 99, 'Z')).toEqual({ value: 'Z', caret: 1 });
      expect(insertAtCursor('ab', null, null, 'Z')).toEqual({ value: 'abZ', caret: 3 });
      expect(insertAtCursor('abc', 2, 1, 'Z')).toEqual({ value: 'abZc', caret: 3 });
    });

    it('counts UTF-8 bytes, so Indian scripts and Arabic count more than their length', () => {
      expect(utf8ByteLength('abc')).toBe(3);
      expect(utf8ByteLength('')).toBe(0);
      expect(utf8ByteLength(null)).toBe(0);
      expect(utf8ByteLength('తె')).toBe(6);
      expect(utf8ByteLength('ع')).toBe(2);
    });

    it('formats byte counts in B, KB and MB', () => {
      expect(formatBytes(0)).toBe('0 B');
      expect(formatBytes(undefined)).toBe('0 B');
      expect(formatBytes(-3)).toBe('0 B');
      expect(formatBytes(512)).toBe('512 B');
      expect(formatBytes(1536)).toBe('1.5 KB');
      expect(formatBytes(3 * 1024 * 1024)).toBe('3.0 MB');
    });

    it('decodes base64 into a blob of the given type with the original bytes', async () => {
      const blob = base64ToBlob(btoa('%PDF-1.7'), 'application/pdf');
      expect(blob.type).toBe('application/pdf');
      expect(blob.size).toBe(8);
      expect(await blob.text()).toBe('%PDF-1.7');
    });

    it('shortens a hash for display', () => {
      expect(shortHash('0123456789abcdef0123')).toBe('0123456789ab');
      expect(shortHash(undefined)).toBe('');
    });
  });

  describe('placeholders', () => {
    it('labels a placeholder with Mustache braces', () => {
      expect(placeholderLabel({ name: 'reportName', availableIn: 'report', type: 'text', description: '' })).toBe('{{reportName}}');
      expect(placeholderLabel({ name: '.', availableIn: 'cells', type: 'text', description: '' })).toBe('{{.}}');
    });

    it('inserts lists and flags as sections and everything else as a value', () => {
      expect(placeholderSnippet({ name: 'rows', availableIn: 'report', type: 'list', description: '' })).toBe('{{#rows}}\n{{/rows}}');
      expect(placeholderSnippet({ name: 'hasRows', availableIn: 'report', type: 'flag', description: '' })).toBe('{{#hasRows}}\n{{/hasRows}}');
      expect(placeholderSnippet({ name: 'rowCount', availableIn: 'report', type: 'number', description: '' })).toBe('{{rowCount}}');
      expect(placeholderSnippet({ name: 'fields', availableIn: 'rows', type: 'map', description: '' })).toBe('{{fields}}');
      expect(placeholderSnippet({ name: '.', availableIn: 'cells', type: 'list', description: '' })).toBe('{{.}}');
    });

    it('writes a section label', () => {
      expect(sectionLabel('rows')).toBe('{{#rows}}');
    });
  });

  describe('parseHtmlTemplateError', () => {
    it('reads a 400 HTML_TEMPLATE_INVALID with field errors and removed constructs', () => {
      const view = parseHtmlTemplateError(httpError(400, {
        code: 'HTML_TEMPLATE_INVALID', message: 'not acceptable',
        details: { fieldErrors: [{ field: 'htmlBody', message: 'Unclosed section rows' }], removed: [{ code: 'REMOVED_ELEMENT', message: 'm', detail: 'script' }] },
      }));
      expect(view.code).toBe('HTML_TEMPLATE_INVALID');
      expect(view.status).toBe(400);
      expect(view.messageKey).toBe('reports.templates.html.errors.invalid');
      expect(view.fieldErrors).toEqual([{ field: 'htmlBody', message: 'Unclosed section rows' }]);
      expect(view.removed[0].detail).toBe('script');
      expect(view.serverMessage).toBe('not acceptable');
    });

    it.each([
      ['PAGES', 'reports.templates.html.errors.limitPages'],
      ['RENDER_TIME', 'reports.templates.html.errors.limitRenderTime'],
      ['ROWS', 'reports.templates.html.errors.limitRows'],
      ['OTHER', 'reports.templates.html.errors.limitGeneric'],
    ])('maps a 422 limit %s to its key with the allowed value', (limit, key) => {
      const view = parseHtmlTemplateError(httpError(422, { code: 'HTML_TEMPLATE_LIMIT', details: { limit, allowed: 50 } }));
      expect(view.messageKey).toBe(key);
      expect(view.params).toEqual({ allowed: 50 });
    });

    it.each([
      [503, 'HTML_TEMPLATE_RENDER_BUSY', 'reports.templates.html.errors.busy'],
      [500, 'HTML_TEMPLATE_RENDER_FAILED', 'reports.templates.html.errors.renderFailed'],
      [400, 'TEMPLATE_KIND_MISMATCH', 'reports.templates.html.errors.kindMismatch'],
      [409, 'CONFLICT', 'reports.templates.html.errors.duplicate'],
      [409, 'DATABASE_CONFLICT', 'reports.templates.html.errors.duplicate'],
      [404, 'NOT_FOUND', 'reports.templates.html.errors.notFound'],
      [409, 'ALREADY_DELETED', 'reports.templates.html.errors.notFound'],
      [400, 'VALIDATION_ERROR', 'reports.templates.html.errors.invalidRequest'],
      [400, 'INVALID_DATA', 'reports.templates.html.errors.invalidRequest'],
      [400, 'BAD_REQUEST', 'reports.templates.html.errors.invalidRequest'],
    ])('maps status %s code %s to %s', (status, code, key) => {
      const view = parseHtmlTemplateError(httpError(status, { code, message: 'x' }));
      expect(view.code).toBe(code);
      expect(view.messageKey).toBe(key);
      expect(view.fieldErrors).toEqual([]);
      expect(view.removed).toEqual([]);
    });

    it.each([
      [0, 'reports.templates.html.errors.network'],
      [403, 'reports.templates.html.errors.forbidden'],
      [404, 'reports.templates.html.errors.notFound'],
      [409, 'reports.templates.html.errors.duplicate'],
      [422, 'reports.templates.html.errors.limitGeneric'],
      [503, 'reports.templates.html.errors.busy'],
      [500, 'reports.templates.html.errors.generic'],
    ])('falls back to the status %s when the answer has no known code', (status, key) => {
      expect(parseHtmlTemplateError(new HttpErrorResponse({ status, error: null })).messageKey).toBe(key);
      expect(parseHtmlTemplateError(httpError(status, { code: 'SOMETHING_NEW' })).messageKey).toBe(key);
    });

    it('keeps the server message for the generic key and copes with non-HTTP errors', () => {
      const unknown = parseHtmlTemplateError(httpError(500, { code: 'INTERNAL_ERROR', message: 'Database down' }));
      expect(unknown.messageKey).toBe('reports.templates.html.errors.generic');
      expect(unknown.serverMessage).toBe('Database down');
      const envelopeOnly = parseHtmlTemplateError(httpError(500, null, 'envelope message'));
      expect(envelopeOnly.serverMessage).toBe('envelope message');
      const legacy = parseHtmlTemplateError({ errorMessage: 'legacy shape' });
      expect(legacy.status).toBe(-1);
      expect(legacy.serverMessage).toBe('legacy shape');
      const nothing = parseHtmlTemplateError(undefined);
      expect(nothing).toEqual({ code: null, status: -1, messageKey: 'reports.templates.html.errors.generic', params: {}, serverMessage: null, fieldErrors: [], removed: [] });
    });

    it('describes an answer that arrived without success', () => {
      expect(unsuccessfulAnswerError('nope')).toMatchObject({ status: 200, messageKey: 'reports.templates.html.errors.generic', serverMessage: 'nope' });
      expect(unsuccessfulAnswerError(undefined).serverMessage).toBeNull();
    });
  });

  describe('checks', () => {
    const removal = { code: 'REMOVED_ELEMENT', removal: true, message: 'removed', detail: 'script' };
    const hint = { code: 'UNKNOWN_PLACEHOLDER', removal: false, message: 'unknown', detail: 'reprotName' };

    it('has no issues without a preview or error', () => {
      expect(collectIssues(null, null)).toBe(NO_HTML_TEMPLATE_ISSUES);
    });

    it('splits removals from hints and blocks saving with one problem per removal when not saveable', () => {
      const issues = collectIssues(preview({ saveable: false, warnings: [removal, removal, hint, { ...hint, detail: 'reprotName' }] }), null);
      expect(issues.removals).toHaveLength(2);
      expect(issues.hints).toHaveLength(2);
      expect(issues.unknownPlaceholders).toEqual(['reprotName']);
      expect(issues.blocking).toBe(2);
    });

    it('a saveable preview blocks nothing, even with hints; an unsaveable one without removals blocks once', () => {
      expect(collectIssues(preview({ warnings: [hint] }), null).blocking).toBe(0);
      expect(collectIssues(preview({ saveable: false, warnings: [] }), null).blocking).toBe(1);
      expect(collectIssues(preview({ warnings: undefined as never }), null).hints).toEqual([]);
    });

    it('an HTML_TEMPLATE_INVALID error wins over the last preview: removed items are removals, field errors count', () => {
      const error = parseHtmlTemplateError(httpError(400, {
        code: 'HTML_TEMPLATE_INVALID',
        details: { fieldErrors: [{ field: 'htmlBody', message: 'bad' }], removed: [{ code: 'REMOVED_URL', message: 'url', detail: 'https://x' }] },
      }));
      const issues = collectIssues(preview({ warnings: [hint] }), error);
      expect(issues.removals).toEqual([{ code: 'REMOVED_URL', removal: true, message: 'url', detail: 'https://x' }]);
      expect(issues.hints).toEqual([]);
      expect(issues.fieldErrors).toHaveLength(1);
      expect(issues.blocking).toBe(2);
      const bare = parseHtmlTemplateError(httpError(400, { code: 'HTML_TEMPLATE_INVALID' }));
      expect(collectIssues(null, bare).blocking).toBe(1);
    });

    it('other errors leave the last preview findings in place', () => {
      const busy = parseHtmlTemplateError(httpError(503, { code: 'HTML_TEMPLATE_RENDER_BUSY' }));
      expect(collectIssues(preview({ saveable: false, warnings: [removal] }), busy).blocking).toBe(1);
    });

    it('lists unknown placeholder names once and skips those without a name', () => {
      expect(unknownPlaceholderNames([hint, hint, { ...hint, detail: null }, removal])).toEqual(['reprotName']);
    });

    it('separates field errors with their own control from the rest', () => {
      const errors = [{ field: 'htmlBody', message: 'a' }, { field: 'paperSize', message: 'b' }, { field: 'reportFormat', message: 'c' }];
      expect(fieldErrorsFor(errors, 'paperSize')).toEqual([{ field: 'paperSize', message: 'b' }]);
      expect(otherFieldErrors(errors)).toEqual([{ field: 'reportFormat', message: 'c' }]);
    });
  });

  describe('drafts and requests', () => {
    it('builds the create request (no time zone when empty)', () => {
      expect(buildHtmlCreateRequest(DRAFT)).toEqual({
        productName: 'PAY', templateName: 'Daily', description: 'Daily html', htmlBody: '<p>{{reportName}}</p>', paperSize: 'A4', orientation: 'LANDSCAPE',
      });
      expect(buildHtmlCreateRequest({ ...DRAFT, timeZone: 'Asia/Kolkata' }).renderTimeZone).toBe('Asia/Kolkata');
    });

    it('builds the update request with only the changeable fields', () => {
      const request = buildHtmlUpdateRequest('T1', { ...DRAFT, timeZone: 'Asia/Dubai' });
      expect(request).toEqual({ id: 'T1', htmlBody: '<p>{{reportName}}</p>', paperSize: 'A4', orientation: 'LANDSCAPE', description: 'Daily html', renderTimeZone: 'Asia/Dubai' });
      expect('productName' in request).toBe(false);
      expect('templateName' in request).toBe(false);
      expect('renderTimeZone' in buildHtmlUpdateRequest('T1', DRAFT)).toBe(false);
    });

    it('builds the preview request without sample data, leaving out empty names and zone', () => {
      expect(buildHtmlPreviewRequest(DRAFT)).toEqual({
        htmlBody: '<p>{{reportName}}</p>', paperSize: 'A4', orientation: 'LANDSCAPE', productName: 'PAY', templateName: 'Daily',
      });
      expect(buildHtmlPreviewRequest({ ...DRAFT, productName: '', templateName: '', timeZone: 'UTC' })).toEqual({
        htmlBody: '<p>{{reportName}}</p>', paperSize: 'A4', orientation: 'LANDSCAPE', timeZone: 'UTC',
      });
    });

    it('fingerprints a draft so any change is noticed', () => {
      expect(draftSnapshot(DRAFT)).toBe(draftSnapshot({ ...DRAFT }));
      expect(draftSnapshot(DRAFT)).not.toBe(draftSnapshot({ ...DRAFT, htmlBody: '<p></p>' }));
      expect(draftSnapshot(DRAFT)).not.toBe(draftSnapshot({ ...DRAFT, timeZone: 'UTC' }));
    });
  });

  describe('htmlSaveBlocker', () => {
    const blocking = (n: number) => ({ ...NO_HTML_TEMPLATE_ISSUES, blocking: n });

    it('asks for a body first', () => {
      expect(htmlSaveBlocker('  ', 0, 100, blocking(3))).toEqual({ key: 'reports.templates.html.save.emptyBody', params: {} });
    });

    it('blocks a body over the size limit, with the limit formatted', () => {
      expect(htmlSaveBlocker('x', 2048, 1024, blocking(0))).toEqual({ key: 'reports.templates.html.editor.tooLarge', params: { max: '1.0 KB' } });
      expect(htmlSaveBlocker('x', 2048, null, blocking(0))).toBeNull();
    });

    it('counts problems in the singular and plural', () => {
      expect(htmlSaveBlocker('x', 1, 100, blocking(1))).toEqual({ key: 'reports.templates.html.save.fixOne', params: { count: 1 } });
      expect(htmlSaveBlocker('x', 1, 100, blocking(4))).toEqual({ key: 'reports.templates.html.save.fixMany', params: { count: 4 } });
      expect(htmlSaveBlocker('x', 1, 100, blocking(0))).toBeNull();
    });
  });
});
