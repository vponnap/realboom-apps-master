import { Injectable } from '@angular/core';
import { APIPath } from '../api-enum';
import {
  ReportsTableId,
  TABLE_ACTION_PRIVILEGES,
  TABLE_API_PATHS,
  TABLE_COLUMN_LABEL_KEYS,
  TableActionPrivileges,
} from './table-searchview.constants';

/**
 * Per-list lookups of the generic table screen: columns, API paths and the privilege behind each action.
 * Column labels are translation keys (the screen translates them); field names and table ids are the original ones.
 */
@Injectable({
  providedIn: 'root'
})
export class TableSearchviewService {
  searchText!: string;

  /** Displayed columns (in order) and, per column, the translation key of its label. */
  public getColumnName(tableID: string): { displayedColumns: string[], columnNames: { [key: string]: string } } {
    const columnNames: { [key: string]: string } = { ...(TABLE_COLUMN_LABEL_KEYS[tableID as ReportsTableId] ?? {}) };
    return { displayedColumns: Object.keys(columnNames), columnNames };
  }

  public getAPIPATH(tableID: string) {
    return TABLE_API_PATHS[tableID as ReportsTableId]?.getAll as APIPath;
  }

  public getDownloadAPIPATH(tableID: string) {
    return TABLE_API_PATHS[tableID as ReportsTableId]?.download as APIPath;
  }

  public getSearchAPIPATH(tableID: string) {
    this.searchText = '';
    return TABLE_API_PATHS[tableID as ReportsTableId]?.search as APIPath;
  }

  public getDeleteAPIPATH(tableID: string) {
    this.searchText = '';
    return TABLE_API_PATHS[tableID as ReportsTableId]?.delete as APIPath;
  }

  /** Privilege codes behind the actions of one list (replaces the original isNewAllowed/isInqAllowed/... bit checks). */
  public getActionPrivileges(tableID: string): TableActionPrivileges | null {
    return TABLE_ACTION_PRIVILEGES[tableID as ReportsTableId] ?? null;
  }
}
