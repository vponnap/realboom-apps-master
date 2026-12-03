import { SearchFilterRequest } from '../../shared/model';
import {
  convertTimeStringToDate, filterFieldMap, formatTime24FromDate, fromDateInputValue, fromDateTimeInputValue, fromTimeInputValue,
  resolveDateFieldType, safeSplitCsvLine, toDateInputValue, toDateTimeInputValue, toggleSelection, toTimeInputValue, transformFilter,
} from './reports-configuration-new.helpers';

const base = Object.assign(new SearchFilterRequest(), { fieldName: 'f', operator: 'EQUAL', condition: 'AND', fieldType: 'STRING', fieldValue: 'v' });
const filter = (over: Partial<SearchFilterRequest>): SearchFilterRequest => ({ ...base, ...over });

describe('resolveDateFieldType', () => {
  const meta = [{ fieldName: 'a', dataType: 'date' }, { fieldName: 'b', dataType: 'DateTime' }, { fieldName: 'c', dataType: 'DECIMAL' }, { fieldName: 'd' }];
  it('keeps DATE and DATETIME whatever the case and treats everything else as STRING', () => {
    expect(resolveDateFieldType('a', meta)).toBe('DATE');
    expect(resolveDateFieldType('b', meta)).toBe('DATETIME');
    expect(resolveDateFieldType('c', meta)).toBe('STRING');
    expect(resolveDateFieldType('d', meta)).toBe('STRING');
    expect(resolveDateFieldType('missing', meta)).toBe('STRING');
    expect(resolveDateFieldType(undefined, meta)).toBe('STRING');
    expect(resolveDateFieldType('a')).toBe('STRING');
  });
});

describe('safeSplitCsvLine', () => {
  it('splits on commas outside quotes and unescapes doubled quotes', () => {
    expect(safeSplitCsvLine('a,"b,c",d')).toEqual(['a', 'b,c', 'd']);
    expect(safeSplitCsvLine('"say ""hi""",x')).toEqual(['say "hi"', 'x']);
    expect(safeSplitCsvLine('')).toEqual(['']);
    expect(safeSplitCsvLine(',')).toEqual(['', '']);
  });
});

describe('schedule time helpers', () => {
  it('formats a date as HH:mm and an empty value as an empty text', () => {
    expect(formatTime24FromDate(new Date(2025, 0, 1, 7, 5))).toBe('07:05');
    expect(formatTime24FromDate(undefined as never)).toBe('');
  });

  it('turns HH:mm into a date today at that time', () => {
    const d = convertTimeStringToDate('23:45');
    expect([d.getHours(), d.getMinutes(), d.getSeconds()]).toEqual([23, 45, 0]);
    expect(d.toDateString()).toBe(new Date().toDateString());
  });
});

describe('transformFilter (types not covered elsewhere)', () => {
  it('sends a DATETIME as an ISO instant, assuming IST when the value has no zone', () => {
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: '2025-01-01T10:00:00' })).fieldValue).toBe('2025-01-01T04:30:00.000Z');
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: '2025-01-01T10:00:00Z' })).fieldValue).toBe('2025-01-01T10:00:00.000Z');
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: '2025-01-01T10:00:00+02:00' })).fieldValue).toBe('2025-01-01T08:00:00.000Z');
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: new Date('2025-02-03T00:00:00Z') })).fieldValue).toBe('2025-02-03T00:00:00.000Z');
  });

  it('keeps a DATETIME that cannot be read, and skips a missing one', () => {
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: 'garbage' })).fieldValue).toBe('garbage');
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: 42 as never })).fieldValue).toBe(42);
    expect(transformFilter(filter({ fieldType: 'DATETIME', fieldValue: null })).fieldValue).toBeNull();
  });

  it('turns any other readable DATE into yyyy-MM-dd and keeps an unreadable one', () => {
    expect(transformFilter(filter({ fieldType: 'DATE', fieldValue: new Date(2025, 4, 6) })).fieldValue).toBe('2025-05-06');
    expect(transformFilter(filter({ fieldType: 'DATE', fieldValue: 'not a date' })).fieldValue).toBe('not a date');
    expect(transformFilter(filter({ fieldType: 'DATE', fieldValue: null })).fieldValue).toBeNull();
  });

  it('moves a date-group STRING one day on and trims other values, including empty ones', () => {
    expect(transformFilter(filter({ fieldType: 'STRING', dateGroup: true, fieldValue: '2025-01-01' })).fieldValue).toBe('2025-01-02');
    expect(transformFilter(filter({ fieldType: 'STRING', dateGroup: true, fieldValue: new Date(Date.UTC(2025, 0, 1)) })).fieldValue).toBe('2025-01-02');
    expect(transformFilter(filter({ fieldType: 'STRING', dateGroup: true, fieldValue: null })).fieldValue).toBe('');
    expect(transformFilter(filter({ fieldType: 'STRING', fieldValue: null })).fieldValue).toBe('');
  });

  it('leaves other field types as they are', () => {
    expect(transformFilter(filter({ fieldType: 'DATERANGE', fieldValue: 'x' })).fieldValue).toBe('x');
    expect(transformFilter(filter({ fieldType: 'TIME', fieldValue: '10:00' })).fieldValue).toBe('10:00');
  });
});

describe('filterFieldMap with a missing label', () => {
  it('still finds an entry by its key', () => {
    expect(filterFieldMap({ code: undefined as never }, 'cod')).toEqual({ code: undefined });
  });
});

describe('native date / time input values', () => {
  it('formats a Date, an ISO string or a plain date for a date input and reads it back as local midnight', () => {
    expect(toDateInputValue(new Date(2025, 4, 6, 13, 0))).toBe('2025-05-06');
    expect(toDateInputValue('2025-05-06')).toBe('2025-05-06');
    expect(toDateInputValue(new Date(2025, 0, 2, 12).toISOString())).toBe('2025-01-02');
    expect(toDateInputValue(null)).toBe('');
    expect(toDateInputValue('garbage')).toBe('');
    expect(toDateInputValue(new Date('x'))).toBe('');
    const d = fromDateInputValue('2025-05-06')!;
    expect([d.getFullYear(), d.getMonth(), d.getDate(), d.getHours()]).toEqual([2025, 4, 6, 0]);
    expect(fromDateInputValue('')).toBeNull();
    expect(fromDateInputValue(undefined)).toBeNull();
  });

  it('round-trips a local date-time through a datetime-local input', () => {
    const value = toDateTimeInputValue(new Date(2025, 0, 1, 9, 5));
    expect(value).toBe('2025-01-01T09:05');
    expect(fromDateTimeInputValue(value)!.getTime()).toBe(new Date(2025, 0, 1, 9, 5).getTime());
    expect(toDateTimeInputValue(undefined)).toBe('');
    expect(fromDateTimeInputValue('nope')).toBeNull();
    expect(fromDateTimeInputValue(null)).toBeNull();
  });

  it('shows a schedule time as HH:mm and reads it back as today at that time', () => {
    expect(toTimeInputValue('07:30')).toBe('07:30');
    expect(toTimeInputValue('07:30:59')).toBe('07:30');
    expect(toTimeInputValue(new Date(2025, 0, 1, 23, 45))).toBe('23:45');
    expect(toTimeInputValue(new Date(2025, 0, 1, 6, 0).toISOString())).toBe('06:00');
    expect(toTimeInputValue(null)).toBe('');
    const t = fromTimeInputValue('08:15')!;
    expect(formatTime24FromDate(t)).toBe('08:15');
    expect(t.toDateString()).toBe(new Date().toDateString());
    expect(fromTimeInputValue('')).toBeNull();
    expect(fromTimeInputValue('x')).toBeNull();
  });
});

describe('toggleSelection', () => {
  it('adds a missing value and removes a present one, always returning a new array', () => {
    const start = ['a'];
    const added = toggleSelection(start, 'b');
    expect(added).toEqual(['a', 'b']);
    expect(added).not.toBe(start);
    expect(toggleSelection(added, 'a')).toEqual(['b']);
    expect(toggleSelection(undefined, 'x')).toEqual(['x']);
    expect(toggleSelection(null, 'x')).toEqual(['x']);
    expect(start).toEqual(['a']);
  });
});
