import { resolvePreviewFormat, splitCsvLine } from './report-preview.helpers';

describe('resolvePreviewFormat', () => {
  it('uses the report format code, upper-cased', () => {
    expect(resolvePreviewFormat('pdf', 'x.csv')).toBe('PDF');
    expect(resolvePreviewFormat('XLSX', null)).toBe('XLSX');
  });

  it('falls back to the file extension', () => {
    expect(resolvePreviewFormat(undefined, 'Report.PDF')).toBe('PDF');
    expect(resolvePreviewFormat('', 'a.xlsx')).toBe('XLSX');
    expect(resolvePreviewFormat(null, 'a.xls')).toBe('XLSX');
    expect(resolvePreviewFormat(null, 'a.txt')).toBe('CSV');
    expect(resolvePreviewFormat(null, undefined)).toBe('CSV');
  });
});

describe('splitCsvLine', () => {
  it('splits on commas', () => {
    expect(splitCsvLine('a,b,c')).toEqual(['a', 'b', 'c']);
  });

  it('keeps commas inside quotes and unescapes doubled quotes', () => {
    expect(splitCsvLine('"a,b",c')).toEqual(['a,b', 'c']);
    expect(splitCsvLine('"say ""hi""",x')).toEqual(['say "hi"', 'x']);
  });

  it('keeps empty cells', () => {
    expect(splitCsvLine('a,,c,')).toEqual(['a', '', 'c', '']);
    expect(splitCsvLine('')).toEqual(['']);
  });
});
