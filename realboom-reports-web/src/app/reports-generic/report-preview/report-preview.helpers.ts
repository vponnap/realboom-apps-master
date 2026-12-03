import { PREVIEW_FORMAT_CSV, PREVIEW_FORMAT_PDF, PREVIEW_FORMAT_XLSX } from './report-preview.constants';

/**
 * The format to preview: the report's own format code when it has one, otherwise the one the file name suggests
 * (.pdf, .xlsx/.xls, anything else is CSV).
 */
export function resolvePreviewFormat(reportFormat: string | null | undefined, fileName: string | null | undefined): string {
  const format = reportFormat?.toUpperCase();
  if (format) {
    return format;
  }

  const name = (fileName ?? '').toLowerCase();
  if (name.endsWith('.pdf')) {
    return PREVIEW_FORMAT_PDF;
  }
  if (name.endsWith('.xlsx') || name.endsWith('.xls')) {
    return PREVIEW_FORMAT_XLSX;
  }
  return PREVIEW_FORMAT_CSV;
}

/** Splits one CSV line into cells: commas inside double quotes stay, a doubled quote is one quote character. */
export function splitCsvLine(line: string): string[] {
  const result: string[] = [];
  let current = '';
  let inQuotes = false;

  for (let i = 0; i < line.length; i++) {
    const char = line[i];

    if (char === '"' && line[i + 1] === '"') {
      current += '"';
      i++;
    } else if (char === '"') {
      inQuotes = !inQuotes;
    } else if (char === ',' && !inQuotes) {
      result.push(current);
      current = '';
    } else {
      current += char;
    }
  }

  result.push(current);
  return result;
}
