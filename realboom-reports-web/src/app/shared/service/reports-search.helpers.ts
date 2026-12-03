import {
  SEARCH_CRITERIA_AND,
  SEARCH_DATE_ONLY_PATTERN,
  SEARCH_DAY_FILTER_FIELDS,
  SEARCH_DEFAULT_SORT_FIELD,
  SEARCH_FAILED_MESSAGE,
  SEARCH_FIELD_SLOTS,
  SEARCH_GENERATED_DATE_FIELD,
  SEARCH_GENERATED_SOURCE_FIELD,
  SEARCH_GENERATED_TIME_FIELD,
  SEARCH_MAX_PAGE_SIZE,
  SEARCH_OPERATORS,
  SEARCH_PATH_PREFIX,
  SEARCH_REQUEST_TYPE_LIST,
  SearchModelName,
  SlotField,
} from './reports-search.constants';

/** One condition of the screens' filter tree (the shape the original Elasticsearch search used). */
export interface LegacyCondition {
  field?: string;
  operator?: string;
  value?: unknown;
  group?: LegacyCondition[];
}

/** The list request the screens build: paging, sort and a nested `requestObject.group` filter tree. */
export interface LegacyListRequest {
  page?: number;
  size?: number;
  sortField?: string;
  sortOrder?: string;
  requestObject?: { group?: LegacyCondition };
}

export interface SearchNode {
  criteria1?: number;
  group?: SearchNode[];
  field?: string;
  operator?: string;
  value?: string;
}

/** What the search service is asked. */
export interface SearchListRequest {
  requestType: string;
  searchQuery?: { group: SearchNode };
  pageNo: number;
  pageSize: number;
  sort?: { field1: string; directionField1: string };
}

export interface SearchDocument {
  id?: string;
  modelKey?: string;
  [slot: string]: unknown;
}

/** What the search service answers. */
export interface SearchListResponse {
  success: boolean;
  errors?: string[];
  object?: { content?: SearchDocument[]; totalElements?: number };
}

/** A list in the shape the screens already read (`responseObject.records` and `total`). */
export interface LegacyListResponse {
  success: boolean;
  message: string;
  responseObject: { records: Record<string, unknown>[]; content: Record<string, unknown>[]; total: number; totalElements: number };
}

export function isSearchPath(path: string): boolean {
  return path.startsWith(SEARCH_PATH_PREFIX);
}

export function searchModelOf(path: string): SearchModelName {
  return path.slice(SEARCH_PATH_PREFIX.length) as SearchModelName;
}

function startOfDay(day: string): string {
  const [year, month, date] = day.split('-').map(Number);
  return new Date(year, month - 1, date, 0, 0, 0, 0).toISOString();
}

function endOfDay(day: string): string {
  const [year, month, date] = day.split('-').map(Number);
  return new Date(year, month - 1, date, 23, 59, 59, 999).toISOString();
}

/** The search conditions one filter of a screen becomes; none when the field has no slot (the filter is dropped). */
function conditionsOf(model: SearchModelName, condition: LegacyCondition): SearchNode[] {
  const requested = condition.field ?? '';
  const field = SEARCH_DAY_FILTER_FIELDS[requested] ?? requested;
  const slot = SEARCH_FIELD_SLOTS[model]?.[field];
  const value = condition.value;
  if (!slot || value === undefined || value === null || value === '') {
    return [];
  }
  const operator = SEARCH_OPERATORS[condition.operator ?? 'EQUAL'] ?? 'EQ';
  const text = String(value);
  if (slot.kind === 'instant' && SEARCH_DATE_ONLY_PATTERN.test(text)) {
    return dayConditions(slot, operator, text);
  }
  return [{ field: slot.slot, operator, value: text }];
}

/** A day compared with a time slot: equal means "within that day", the range operators take the start or the end of it. */
function dayConditions(slot: SlotField, operator: string, day: string): SearchNode[] {
  switch (operator) {
    case 'EQ':
      return [
        { field: slot.slot, operator: 'GE', value: startOfDay(day) },
        { field: slot.slot, operator: 'LE', value: endOfDay(day) },
      ];
    case 'GE':
    case 'LT':
      return [{ field: slot.slot, operator, value: startOfDay(day) }];
    default:
      return [{ field: slot.slot, operator, value: endOfDay(day) }];
  }
}

function flatten(node: LegacyCondition | undefined): LegacyCondition[] {
  if (!node) {
    return [];
  }
  if (node.field) {
    return [node];
  }
  return (node.group ?? []).flatMap(flatten);
}

/**
 * The search-service request for a list request of the screens. Filters on fields the model does not index are dropped, and
 * the screens' "newest first" (sort by `id`) is the search service's default order.
 */
export function toSearchRequest(model: SearchModelName, legacy: LegacyListRequest): SearchListRequest {
  const conditions = flatten(legacy.requestObject?.group).flatMap((c) => conditionsOf(model, c));
  const request: SearchListRequest = {
    requestType: SEARCH_REQUEST_TYPE_LIST,
    pageNo: Math.max(0, legacy.page ?? 0),
    pageSize: Math.min(SEARCH_MAX_PAGE_SIZE, Math.max(1, legacy.size ?? 10)),
  };
  if (conditions.length) {
    request.searchQuery = { group: { criteria1: SEARCH_CRITERIA_AND, group: conditions } };
  }
  const sortSlot = legacy.sortField && legacy.sortField !== SEARCH_DEFAULT_SORT_FIELD
    ? SEARCH_FIELD_SLOTS[model]?.[legacy.sortField]
    : undefined;
  if (sortSlot) {
    request.sort = { field1: sortSlot.slot, directionField1: (legacy.sortOrder ?? 'DESC').toUpperCase() };
  }
  return request;
}

function valueOf(kind: SlotField['kind'], raw: unknown): unknown {
  switch (kind) {
    case 'boolean':
      return raw === true || raw === 'true';
    case 'number':
      return typeof raw === 'number' ? raw : Number(raw);
    case 'instant':
      return typeof raw === 'number' ? new Date(raw).toISOString() : raw;
    default:
      return raw;
  }
}

function pad(value: number): string {
  return String(value).padStart(2, '0');
}

/** A row of a list as the screens read it: its fields by name, the record id, and (for reports) the generation date and time. */
export function toRow(model: SearchModelName, document: SearchDocument): Record<string, unknown> {
  const row: Record<string, unknown> = { id: document.modelKey };
  for (const [field, { slot, kind }] of Object.entries(SEARCH_FIELD_SLOTS[model] ?? {})) {
    const raw = document[slot];
    if (raw !== undefined && raw !== null) {
      row[field] = valueOf(kind, raw);
    }
  }
  const started = row[SEARCH_GENERATED_SOURCE_FIELD];
  if (typeof started === 'string') {
    const at = new Date(started);
    row[SEARCH_GENERATED_DATE_FIELD] = `${at.getFullYear()}-${pad(at.getMonth() + 1)}-${pad(at.getDate())}`;
    row[SEARCH_GENERATED_TIME_FIELD] = `${pad(at.getHours())}:${pad(at.getMinutes())}:${pad(at.getSeconds())}`;
  }
  return row;
}

/** The answer of the search service in the shape the screens read. */
export function toLegacyResponse(model: SearchModelName, response: SearchListResponse): LegacyListResponse {
  const records = (response.object?.content ?? []).map((d) => toRow(model, d));
  const total = response.object?.totalElements ?? records.length;
  return {
    success: response.success,
    message: response.success ? '' : (response.errors ?? []).join(', ') || SEARCH_FAILED_MESSAGE,
    responseObject: { records, content: records, total, totalElements: total },
  };
}
