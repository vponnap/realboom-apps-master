import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { TABLE_IDS, TABLE_ACTION_PRIVILEGES, TABLE_API_PATHS, TABLE_COLUMN_LABEL_KEYS } from './table-searchview.constants';
import { TableSearchviewService } from './table-searchview.service';

const ALL_TABLES = Object.values(TABLE_IDS);
const en = JSON.parse(readFileSync(join(process.cwd(), 'src/assets/i18n/en.json'), 'utf8')) as Record<string, unknown>;

function lookup(key: string): unknown {
  return key.split('.').reduce<unknown>((node, part) => (node as Record<string, unknown> | undefined)?.[part], en);
}

describe('TableSearchviewService', () => {
  const service = new TableSearchviewService();

  it('gives every list columns ending with the action column, in the original order', () => {
    expect(service.getColumnName('SYSTEM_CONFIGURATION').displayedColumns).toEqual(['productName', 'description', 'databaseProvider', 'storageProvider', 'version', 'active', 'action']);
    expect(service.getColumnName('REPORTS').displayedColumns).toEqual(['productName', 'reportFormat', 'fileName', 'fileStatus', 'fileStorageChannel', 'totalRecordsProcessed', 'fileGeneratedDate', 'fileGeneratedTime', 'merchantId', 'action']);
    for (const id of ALL_TABLES) {
      const { displayedColumns } = service.getColumnName(id);
      expect(displayedColumns.length).toBeGreaterThan(1);
      expect(displayedColumns[displayedColumns.length - 1]).toBe('action');
    }
    expect(service.getColumnName('NOPE')).toEqual({ displayedColumns: [], columnNames: {} });
  });

  it('every column label is a translation key that exists in the English file', () => {
    for (const id of ALL_TABLES) {
      for (const key of Object.values(TABLE_COLUMN_LABEL_KEYS[id])) {
        expect(typeof lookup(key), `${id}: ${key}`).toBe('string');
      }
    }
  });

  it('every list has its read and search paths; deletable lists have a delete path, REPORTS a download path', () => {
    for (const id of ALL_TABLES) {
      expect(service.getAPIPATH(id)).toBe(TABLE_API_PATHS[id].getAll);
      expect(service.getSearchAPIPATH(id)).toBe(TABLE_API_PATHS[id].search);
    }
    expect(service.getDeleteAPIPATH('SYSTEM_CONFIGURATION')).toBe('/system-configuration/delete');
    expect(service.getDeleteAPIPATH('REPORTS')).toBeUndefined();
    expect(service.getDownloadAPIPATH('REPORTS')).toBe('/download-report');
    expect(service.getDownloadAPIPATH('AUDITLOG')).toBeUndefined();
  });

  it('maps the actions to privilege codes: create/delete only where the original offered them, search always', () => {
    for (const id of ALL_TABLES) expect(TABLE_ACTION_PRIVILEGES[id].search).toBeTruthy();
    expect(service.getActionPrivileges('SYSTEM_CONFIGURATION')).toMatchObject({ create: REPORTS_PRIVILEGES.systemConfigCreate, delete: REPORTS_PRIVILEGES.systemConfigRemove });
    expect(service.getActionPrivileges('REPORTS_CONFIGURATION')?.create).toBe(REPORTS_PRIVILEGES.configCreate);
    expect(service.getActionPrivileges('REPORTS_CUSTOM_FIELDS')?.create).toBeUndefined();
    expect(service.getActionPrivileges('REPORTS_TEMPLATE')?.delete).toBe(REPORTS_PRIVILEGES.templateRemove);
    expect(service.getColumnName('REPORTS_TEMPLATE').displayedColumns).toEqual(['productName', 'templateName', 'templateKind', 'description', 'reportFormat', 'version', 'active', 'action']);
    expect(service.getActionPrivileges('REPORTS')).toMatchObject({ preview: REPORTS_PRIVILEGES.generatedPreviewCreate, download: REPORTS_PRIVILEGES.generatedDownloadCreate, retry: REPORTS_PRIVILEGES.generatedRetryCreate });
    expect(service.getActionPrivileges('REPORTS')?.view).toBeUndefined();
    expect(service.getActionPrivileges('NOPE')).toBeNull();
  });
});
