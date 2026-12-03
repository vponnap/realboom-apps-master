import { TemplateKind } from '../html-template.model';

/** Backend codes of the two template kinds. */
export const TEMPLATE_KIND_STYLE: TemplateKind = 'STYLE';
export const TEMPLATE_KIND_HTML: TemplateKind = 'HTML';

/**
 * The template kind a value names, or null when it names none (a list row from the search index may not carry the kind;
 * callers then ask `/inq` or treat the row as either kind).
 */
export function templateKindOf(value: unknown): TemplateKind | null {
  return value === TEMPLATE_KIND_HTML || value === TEMPLATE_KIND_STYLE ? (value as TemplateKind) : null;
}

/** True when the value is the HTML kind. */
export function isHtmlTemplateKind(value: unknown): boolean {
  return templateKindOf(value) === TEMPLATE_KIND_HTML;
}
