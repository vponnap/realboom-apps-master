/**
 * Shared values for the `rou-common-table` column definitions every list screen keeps in its
 * own `*.constants.ts`. The table renders each cell as plain text, so dates, money and blanks
 * are formatted by the column's `render` through the helpers in `shared/utils/table-cells.ts`.
 */

/** Shown in a cell when the row has no value for it - matches what rou-common-table prints itself. */
export const EMPTY_CELL = '—';

/** Angular date-pipe formats used across the list screens (plain English until the i18n pass). */
export const CELL_DATE_FORMAT = 'MMM d, y';
export const CELL_DATE_TIME_FORMAT = 'MMM d, y, h:mm a';
export const CELL_TIMESTAMP_FORMAT = 'd MMM y, HH:mm';

/** Locale for `formatDate` / `formatCurrency` in render functions (the app has no i18n yet). */
export const CELL_LOCALE = 'en-US';

/** Text labels for an on/off `active` flag (packs, plans, config options, sessions). */
export const ACTIVE_LABEL = 'Active';
export const INACTIVE_LABEL = 'Inactive';

/** Default page sizes offered by `rou-table-footer` on the list screens. */
export const TABLE_PAGE_SIZE_OPTIONS: number[] = [10, 20, 50];
