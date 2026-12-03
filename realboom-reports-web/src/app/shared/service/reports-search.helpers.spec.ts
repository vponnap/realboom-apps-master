import { SEARCH_MODELS } from './reports-search.constants';
import {
  isSearchPath, searchModelOf, toLegacyResponse, toRow, toSearchRequest, LegacyListRequest,
} from './reports-search.helpers';

const tree = (...conditions: { field: string; operator: string; value: unknown }[]): LegacyListRequest => ({
  page: 1,
  size: 10,
  sortField: 'id',
  sortOrder: 'DESC',
  requestObject: { group: { group: [{ group: conditions }] } },
});

describe('reports search helpers', () => {
  it('recognises the search paths and their model', () => {
    expect(isSearchPath('@search/report')).toBe(true);
    expect(isSearchPath('/stats/count')).toBe(false);
    expect(searchModelOf('@search/report-template')).toBe(SEARCH_MODELS.template);
  });

  it('asks for the plain list when nothing is filtered, in the default order, within the page ceiling', () => {
    const request = toSearchRequest(SEARCH_MODELS.report, { page: 3, size: 100, sortField: 'id' });

    expect(request).toEqual({ requestType: 'LIST', pageNo: 3, pageSize: 50 });
  });

  it("turns the screens' filters into conditions on the slots of the model, dropping fields it does not index", () => {
    const request = toSearchRequest(SEARCH_MODELS.report, tree(
      { field: 'productName', operator: 'EQUAL', value: 'Matrimony' },
      { field: 'fileStatus', operator: 'EQUAL', value: 'FAILED' },
      { field: 'mailProvider', operator: 'EQUAL', value: 'x' },
      { field: 'merchantId', operator: 'EQUAL', value: '' },
    ));

    expect(request.searchQuery).toEqual({
      group: {
        criteria1: 0,
        group: [
          { field: 'text1', operator: 'EQ', value: 'Matrimony' },
          { field: 'text5', operator: 'EQ', value: 'FAILED' },
        ],
      },
    });
  });

  it('compares a day filter with the start of the generation: equal is the whole day, ranges take its start or end', () => {
    const equal = toSearchRequest(SEARCH_MODELS.report, tree({ field: 'fileGeneratedDate', operator: 'EQUAL', value: '2026-10-24' }));
    const from = toSearchRequest(SEARCH_MODELS.report, tree({ field: 'fileGeneratedDate', operator: 'GTE', value: '2026-10-24' }));
    const to = toSearchRequest(SEARCH_MODELS.report, tree({ field: 'fileGeneratedDate', operator: 'LTE', value: '2026-10-24' }));

    const equalNodes = equal.searchQuery!.group.group!;
    expect(equalNodes.map((n) => [n.field, n.operator])).toEqual([['datetime1', 'GE'], ['datetime1', 'LE']]);
    expect(new Date(equalNodes[0].value!).getHours()).toBe(0);
    expect(new Date(equalNodes[1].value!).getHours()).toBe(23);
    expect(from.searchQuery!.group.group).toEqual([{ field: 'datetime1', operator: 'GE', value: equalNodes[0].value }]);
    expect(to.searchQuery!.group.group).toEqual([{ field: 'datetime1', operator: 'LE', value: equalNodes[1].value }]);
  });

  it('keeps a full timestamp as it is and falls back to equality for an unknown operator', () => {
    const request = toSearchRequest(SEARCH_MODELS.auditLog, tree({ field: 'timestamp', operator: 'WHATEVER', value: '2026-10-24T05:00:00Z' }));

    expect(request.searchQuery!.group.group).toEqual([{ field: 'datetime1', operator: 'EQ', value: '2026-10-24T05:00:00Z' }]);
  });

  it('sorts by the slot of a named field and ignores a sort field the model does not have', () => {
    const sorted = toSearchRequest(SEARCH_MODELS.template, { sortField: 'templateName', sortOrder: 'asc' });
    const unknown = toSearchRequest(SEARCH_MODELS.template, { sortField: 'nothing' });

    expect(sorted.sort).toEqual({ field1: 'text1', directionField1: 'ASC' });
    expect(unknown.sort).toBeUndefined();
    expect(toSearchRequest(SEARCH_MODELS.template, { page: -2, size: 0 })).toMatchObject({ pageNo: 0, pageSize: 1 });
  });

  it('gives a row its record id, typed fields and the generation date and time', () => {
    const started = new Date(2026, 9, 24, 7, 5, 9).getTime();

    const row = toRow(SEARCH_MODELS.report, {
      modelKey: 'r1', text1: 'Matrimony', text5: 'GENERATED', text12: 'out/a.csv', number1: 120, datetime1: started,
    });

    expect(row).toMatchObject({
      id: 'r1', productName: 'Matrimony', fileStatus: 'GENERATED', filePath: 'out/a.csv', totalRecordsProcessed: 120,
      fileGeneratedDate: '2026-10-24', fileGeneratedTime: '07:05:09',
    });
    expect(row['executionStartTime']).toBe(new Date(started).toISOString());
  });

  it('reads flags and numbers from their text, and leaves slots without a value out', () => {
    const row = toRow(SEARCH_MODELS.configuration, { modelKey: 'c1', text4: 'true', text5: 'false', number1: '3' });

    expect(row).toEqual({ id: 'c1', active: true, deprecated: false, version: 3 });
  });

  it('answers in the shape the screens read, with the total and the message of a failure', () => {
    const ok = toLegacyResponse(SEARCH_MODELS.template, {
      success: true, object: { content: [{ modelKey: 't1', text1: 'Monthly' }], totalElements: 41 },
    });
    const empty = toLegacyResponse(SEARCH_MODELS.template, { success: true });
    const failed = toLegacyResponse(SEARCH_MODELS.template, { success: false, errors: ['Unknown model', 'x'] });
    const unexplained = toLegacyResponse(SEARCH_MODELS.template, { success: false });

    expect(ok.responseObject.records).toEqual([{ id: 't1', templateName: 'Monthly' }]);
    expect(ok.responseObject.total).toBe(41);
    expect(ok.responseObject.totalElements).toBe(41);
    expect(empty.responseObject).toMatchObject({ records: [], total: 0 });
    expect(failed).toMatchObject({ success: false, message: 'Unknown model, x' });
    expect(unexplained.message).toBeTruthy();
  });
});
