import { SearchFilterRequest } from '../../shared/model';
import {
  areTransactionRulesInvalidFor,
  convertTimeStringToDate,
  filterFieldMap,
  formatTime24FromDate,
  groupColumnsByCollection,
  isValidCronExpression,
  normalizeCronInput,
  pickFlaggedFieldLabels,
  resolveDateFieldType,
  safeSplitCsvLine,
  transformFilter,
} from './reports-configuration-new.helpers';

describe('cron handling', () => {
  it('spreads a compact 6 character expression into six fields', () => {
    expect(normalizeCronInput('000000')).toBe('0 0 0 0 0 0');
    expect(normalizeCronInput('00****')).toBe('0 0 * * * *');
  });

  it('rejects digits/asterisks without spaces that are not 6 characters long', () => {
    expect(normalizeCronInput('00000')).toBeNull();
    expect(normalizeCronInput('0000000')).toBeNull();
  });

  it('trims and collapses repeated spaces', () => {
    expect(normalizeCronInput('  0   0 19  * * *  ')).toBe('0 0 19 * * *');
  });

  it('accepts the 6 field (seconds) form and aliases, rejects the rest', () => {
    expect(isValidCronExpression('0 0 19 * * *')).toBe(true);
    expect(isValidCronExpression('0 0 19 * * MON')).toBe(true);
    expect(isValidCronExpression('0 0 25 * * *')).toBe(false);
    expect(isValidCronExpression('not a cron')).toBe(false);
  });
});

describe('areTransactionRulesInvalidFor', () => {
  const ok = { transactionType: 'PURCHASE', types: ['AUTH'], status: ['APPROVED'] };

  it('is only checked for SUMMARY reports', () => {
    expect(areTransactionRulesInvalidFor('GENERAL', [[{ ...ok, types: [] }]])).toBe(false);
    expect(areTransactionRulesInvalidFor('DETAILED_SUMMARY', [[{ ...ok, types: [] }]])).toBe(false);
  });

  it('requires a transaction type, at least one type and one status per rule', () => {
    expect(areTransactionRulesInvalidFor('SUMMARY', [[ok]])).toBe(false);
    expect(areTransactionRulesInvalidFor('SUMMARY', [[{ ...ok, transactionType: '' }]])).toBe(true);
    expect(areTransactionRulesInvalidFor('SUMMARY', [[{ ...ok, types: [] }]])).toBe(true);
    expect(areTransactionRulesInvalidFor('SUMMARY', [[ok, { ...ok, status: [] }]])).toBe(true);
  });

  it('treats missing rule lists as valid', () => {
    expect(areTransactionRulesInvalidFor('SUMMARY', undefined)).toBe(false);
    expect(areTransactionRulesInvalidFor('SUMMARY', [undefined])).toBe(false);
  });
});

describe('groupColumnsByCollection (multi collection header columns)', () => {
  const labels = { 'orders.id': 'Order Id', 'orders.total': 'Total', 'users.name': 'User' };

  it('groups collection.field keys by collection and labels each field', () => {
    expect(groupColumnsByCollection(['orders.id', 'orders.total', 'users.name'], labels)).toEqual({
      orders: { id: 'Order Id', total: 'Total' },
      users: { name: 'User' },
    });
  });

  it('falls back to the field name when there is no label', () => {
    expect(groupColumnsByCollection(['orders.status'], labels)).toEqual({ orders: { status: 'status' } });
  });

  it('skips keys that are not collection.field', () => {
    expect(groupColumnsByCollection(['orders', '.x'], labels)).toEqual({});
  });

  it('returns null when the selection is not an array', () => {
    expect(groupColumnsByCollection({ a: 1 }, labels)).toBeNull();
    expect(groupColumnsByCollection(undefined, labels)).toBeNull();
  });
});

describe('pickFlaggedFieldLabels (amount / date field options)', () => {
  const metas = [
    { fieldName: 'amt', headerName: 'Amount', amountGroup: true },
    { fieldName: 'created', headerName: 'Created', dateGroup: true },
    { fieldName: 'name', headerName: 'Name' },
  ];

  it('keeps only the flagged fields as fieldName -> headerName', () => {
    expect(pickFlaggedFieldLabels(metas, 'amountGroup')).toEqual({ amt: 'Amount' });
    expect(pickFlaggedFieldLabels(metas, 'dateGroup')).toEqual({ created: 'Created' });
  });
});

describe('resolveDateFieldType', () => {
  const metas = [
    { fieldName: 'a', dataType: 'date' },
    { fieldName: 'b', dataType: 'DATETIME' },
    { fieldName: 'c', dataType: 'STRING' },
    { fieldName: 'd' },
  ];

  it('keeps DATE and DATETIME (any case) and defaults everything else to STRING', () => {
    expect(resolveDateFieldType('a', metas)).toBe('DATE');
    expect(resolveDateFieldType('b', metas)).toBe('DATETIME');
    expect(resolveDateFieldType('c', metas)).toBe('STRING');
    expect(resolveDateFieldType('d', metas)).toBe('STRING');
    expect(resolveDateFieldType('zzz', metas)).toBe('STRING');
    expect(resolveDateFieldType(undefined, metas)).toBe('STRING');
    expect(resolveDateFieldType('a', [])).toBe('STRING');
  });
});

describe('safeSplitCsvLine', () => {
  it('splits on commas outside quotes', () => {
    expect(safeSplitCsvLine('a,b,"c,d",e')).toEqual(['a', 'b', 'c,d', 'e']);
  });
  it('turns doubled quotes into a quote', () => {
    expect(safeSplitCsvLine('"say ""hi""",x')).toEqual(['say "hi"', 'x']);
  });
  it('keeps empty cells', () => {
    expect(safeSplitCsvLine('a,,c,')).toEqual(['a', '', 'c', '']);
  });
});

describe('schedule time helpers', () => {
  it('round trips HH:mm', () => {
    expect(formatTime24FromDate(convertTimeStringToDate('07:05'))).toBe('07:05');
    expect(formatTime24FromDate(convertTimeStringToDate('23:59'))).toBe('23:59');
  });
  it('returns an empty string for no date', () => {
    expect(formatTime24FromDate(null as unknown as Date)).toBe('');
  });
});

describe('transformFilter', () => {
  const base: SearchFilterRequest = {
    fieldName: 'f', fieldValue: '', fieldType: 'STRING', fieldEndValue: '', condition: '', operator: 'EQ', dateGroup: false,
  } as SearchFilterRequest;

  it('assumes IST for a DATETIME typed without a time zone', () => {
    const out = transformFilter({ ...base, fieldType: 'DATETIME', fieldValue: '2025-01-02T10:00:00' });
    expect(out.fieldValue).toBe('2025-01-02T04:30:00.000Z');
  });

  it('keeps an explicit offset of a DATETIME', () => {
    const out = transformFilter({ ...base, fieldType: 'DATETIME', fieldValue: '2025-01-02T10:00:00Z' });
    expect(out.fieldValue).toBe('2025-01-02T10:00:00.000Z');
  });

  it('reorders dd-mm-yyyy dates and keeps yyyy-mm-dd', () => {
    expect(transformFilter({ ...base, fieldType: 'DATE', fieldValue: '31-12-2025' }).fieldValue).toBe('2025-12-31');
    expect(transformFilter({ ...base, fieldType: 'DATE', fieldValue: '2025-12-31' }).fieldValue).toBe('2025-12-31');
  });

  it('turns an INTEGER into its string form and an empty one into an empty string', () => {
    expect(transformFilter({ ...base, fieldType: 'INTEGER', fieldValue: '0042' }).fieldValue).toBe('42');
    expect(transformFilter({ ...base, fieldType: 'INTEGER', fieldValue: '' }).fieldValue).toBe('');
  });

  it('maps BOOLEAN true/1 to "true" and anything else to "false"', () => {
    expect(transformFilter({ ...base, fieldType: 'BOOLEAN', fieldValue: 'true' }).fieldValue).toBe('true');
    expect(transformFilter({ ...base, fieldType: 'BOOLEAN', fieldValue: '1' }).fieldValue).toBe('true');
    expect(transformFilter({ ...base, fieldType: 'BOOLEAN', fieldValue: 'no' }).fieldValue).toBe('false');
  });

  it('trims STRING values', () => {
    expect(transformFilter({ ...base, fieldValue: '  abc ' }).fieldValue).toBe('abc');
  });

  it('does not mutate its input', () => {
    const input = { ...base, fieldType: 'INTEGER', fieldValue: '7' } as SearchFilterRequest;
    transformFilter(input);
    expect(input.fieldValue).toBe('7');
  });
});

describe('filterFieldMap', () => {
  const map = { cust_id: 'Customer', amt: 'Amount' };
  it('matches on label or key, case-insensitively', () => {
    expect(filterFieldMap(map, 'cust')).toEqual({ cust_id: 'Customer' });
    expect(filterFieldMap(map, 'AMOUNT')).toEqual({ amt: 'Amount' });
  });
  it('returns a copy for an empty search and {} for no map', () => {
    expect(filterFieldMap(map, '  ')).toEqual(map);
    expect(filterFieldMap(map, '')).not.toBe(map);
    expect(filterFieldMap(undefined, 'x')).toEqual({});
  });
});
