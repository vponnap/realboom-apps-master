/** The part of a report specification the read-only view needs to list its columns. */
export interface ColumnsSource {
  headerColumns?: unknown;
  customizedHeaderColumns?: unknown;
}

/**
 * Number of columns of a report specification: the plain header columns when they are an array, otherwise the
 * customized header columns when they are an object (key = column code), otherwise zero.
 */
export function totalColumnsOf(spec: ColumnsSource | null | undefined): number {
  if (Array.isArray(spec?.headerColumns)) {
    return spec.headerColumns.length;
  }
  if (spec?.customizedHeaderColumns && typeof spec.customizedHeaderColumns === 'object') {
    return Object.keys(spec.customizedHeaderColumns).length;
  }
  return 0;
}

/** Labels of the selected columns, same precedence as {@link totalColumnsOf}. */
export function selectedColumnsOf(spec: ColumnsSource | null | undefined): string[] {
  if (Array.isArray(spec?.headerColumns)) {
    return spec.headerColumns as string[];
  }
  if (spec?.customizedHeaderColumns && typeof spec.customizedHeaderColumns === 'object') {
    return Object.values(spec.customizedHeaderColumns as Record<string, string>);
  }
  return [];
}
