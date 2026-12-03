import { isHtmlTemplateKind, TEMPLATE_KIND_HTML, TEMPLATE_KIND_STYLE, templateKindOf } from './template-kind.util';

describe('template kind util', () => {
  it('recognises the two backend codes exactly', () => {
    expect(templateKindOf('HTML')).toBe(TEMPLATE_KIND_HTML);
    expect(templateKindOf('STYLE')).toBe(TEMPLATE_KIND_STYLE);
  });

  it('answers null for anything else (missing kind on a search row, other case, other types)', () => {
    expect(templateKindOf(undefined)).toBeNull();
    expect(templateKindOf(null)).toBeNull();
    expect(templateKindOf('html')).toBeNull();
    expect(templateKindOf('')).toBeNull();
    expect(templateKindOf(1)).toBeNull();
  });

  it('isHtmlTemplateKind is true only for HTML', () => {
    expect(isHtmlTemplateKind('HTML')).toBe(true);
    expect(isHtmlTemplateKind('STYLE')).toBe(false);
    expect(isHtmlTemplateKind(undefined)).toBe(false);
  });
});
