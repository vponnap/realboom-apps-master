/**
 * DTOs of Rider_ConfigService `setting/dto/*` (DefinitionView, ValueView, PendingView, SettingSummary,
 * SettingDetail, HistoryView, ChangeOutcomeView, SetSettingRequest, RollbackRequest) and `city` (CityView).
 */
export type ValueType = 'STRING' | 'INT' | 'DECIMAL' | 'BOOLEAN' | 'DURATION_SECONDS' | 'ENUM' | 'JSON';
export type Risk = 'LOW' | 'HIGH';
export type ScopeType = 'GLOBAL' | 'CITY';
export type ChangeStatus = 'APPLIED' | 'SCHEDULED' | 'PENDING_APPROVAL';

export interface SettingDefinition {
  key: string;
  valueType: ValueType;
  defaultValue: string | null;
  min: string | null;
  max: string | null;
  enumValues: string[] | null;
  unit: string | null;
  category: string;
  description: string | null;
  risk: Risk;
  cityOverridable: boolean;
  ownerService: string | null;
  active: boolean;
}

export interface PendingChange {
  action: string;
  value: string | null;
  effectiveFrom: string | null;
  reason: string | null;
  maker: string | null;
  changeRequestId: string | null;
}

export interface SettingValue {
  scopeType: ScopeType;
  cityCode: string | null;
  value: string | null;
  version: number;
  status: string;
  effectiveFrom: string | null;
  setBy: string | null;
  reason: string | null;
  pending: PendingChange | null;
}

export interface SettingSummary {
  definition: SettingDefinition;
  globalValue: SettingValue | null;
  effectiveGlobal: string | null;
  cityOverrideCount: number;
}

export type HistoryAction = 'SET' | 'REMOVE' | 'ROLLBACK' | 'SCHEDULED_ACTIVATED';

export interface HistoryEntry {
  id: number;
  key: string;
  scopeType: ScopeType;
  cityCode: string | null;
  version: number;
  oldValue: string | null;
  newValue: string | null;
  action: string;
  reason: string | null;
  maker: string | null;
  checker: string | null;
  changeRequestId: string | null;
  effectiveFrom: string | null;
  createdAt: string;
}

export interface SettingDetailView {
  definition: SettingDefinition;
  globalValue: SettingValue | null;
  effectiveGlobal: string | null;
  cityOverrides: SettingValue[];
  recentChanges: HistoryEntry[];
}

/** JSON-compatible value sent to the server. */
export type SettingPayloadValue = string | number | boolean | Record<string, unknown> | unknown[] | null;

export interface SetSettingRequest {
  scope: ScopeType;
  cityCode?: string;
  value: SettingPayloadValue;
  reason: string;
  effectiveFrom?: string;
}

/** Exactly one of toVersion / historyId. */
export interface RollbackRequest {
  toVersion?: number;
  historyId?: number;
  scope: ScopeType;
  cityCode?: string;
  reason: string;
}

export interface ChangeOutcome {
  status: ChangeStatus;
  version: number | null;
  changeRequestId: string | null;
  effectiveFrom: string | null;
}

export interface CityOption {
  code: string;
  name: string;
  timezone?: string;
  active: boolean;
}

export interface SettingListFilter {
  q?: string;
  category?: string;
  risk?: Risk | '';
}

export interface SettingGroup {
  category: string;
  items: SettingSummary[];
}

/** A value shaped for display: either a translation key or literal text (API data is never translated). */
export interface FormattedValue {
  textKey: string | null;
  text: string;
  unit: string | null;
}

export interface ConstraintHint {
  key: string;
  params: Record<string, string>;
}
